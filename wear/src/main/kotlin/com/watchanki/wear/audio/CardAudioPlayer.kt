package com.watchanki.wear.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.watchanki.shared.parser.AudioRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Lightweight audio player for local Anki `[sound:filename]` clips and `[anki:tts ...]` segments.
 *
 * Uses platform [MediaPlayer] with `prepareAsync()` instead of ExoPlayer to save ~4 MB DEX,
 * background decoder threads, and allocator buffers on Galaxy Watch 6. All queue and state
 * mutations are serialized on the main looper.
 */
class CardAudioPlayer(
    private val context: Context,
    private val resolveMedia: (String) -> File?,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingTts: AudioRef.TtsSegment? = null
    private var released = false
    private var playbackGeneration = 0

    private var playQueue: ArrayDeque<AudioRef> = ArrayDeque()
    private val _playingLabel = MutableStateFlow<String?>(null)
    val playingLabel: StateFlow<String?> = _playingLabel.asStateFlow()

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusRequest: AudioFocusRequest = AudioFocusRequest.Builder(
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
    )
        .setAudioAttributes(audioAttributes)
        .build()

    fun playAll(refs: List<AudioRef>) {
        if (refs.isEmpty() || released) return
        runOnMain {
            if (released) return@runOnMain
            stopInternal()
            playQueue = ArrayDeque(refs)
            playNext()
        }
    }

    fun playSingle(ref: AudioRef) {
        if (released) return
        runOnMain {
            if (released) return@runOnMain
            stopInternal()
            playQueue = ArrayDeque(listOf(ref))
            playNext()
        }
    }

    fun stop() {
        runOnMain { stopInternal() }
    }

    fun release() {
        released = true
        runOnMain {
            stopInternal()
            mediaPlayer?.release()
            mediaPlayer = null
            tts?.shutdown()
            tts = null
            ttsReady = false
        }
    }

    private fun stopInternal() {
        playbackGeneration += 1
        playQueue.clear()
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.reset()
            }
        }
        tts?.stop()
        pendingTts = null
        if (_playingLabel.value != null) {
            _playingLabel.value = null
        }
        audioManager.abandonAudioFocusRequest(focusRequest)
    }

    private fun playNext() {
        if (released) return
        val next = playQueue.removeFirstOrNull()
        if (next == null) {
            _playingLabel.value = null
            audioManager.abandonAudioFocusRequest(focusRequest)
            return
        }

        audioManager.requestAudioFocus(focusRequest)
        when (next) {
            is AudioRef.SoundFile -> playSoundFile(next)
            is AudioRef.TtsSegment -> speakTts(next)
        }
    }

    private fun playSoundFile(ref: AudioRef.SoundFile) {
        val file = resolveMedia(ref.filename)
        if (file == null || !file.exists()) {
            playNext()
            return
        }
        val gen = ++playbackGeneration
        _playingLabel.value = ref.filename

        val player = mediaPlayer ?: MediaPlayer().also { created ->
            created.setAudioAttributes(audioAttributes)
            mediaPlayer = created
        }

        val started = runCatching {
            player.reset()
            player.setAudioAttributes(audioAttributes)
            player.setOnPreparedListener { mp ->
                if (!released && gen == playbackGeneration) {
                    runCatching { mp.start() }.onFailure { playNext() }
                }
            }
            player.setOnCompletionListener {
                if (!released && gen == playbackGeneration) {
                    playNext()
                }
            }
            player.setOnErrorListener { _, _, _ ->
                if (!released && gen == playbackGeneration) {
                    playNext()
                }
                true
            }
            player.setDataSource(context, Uri.fromFile(file))
            player.prepareAsync()
        }

        if (started.isFailure) {
            playNext()
        }
    }

    private fun speakTts(segment: AudioRef.TtsSegment) {
        val gen = ++playbackGeneration
        _playingLabel.value = segment.text.take(18)
        if (tts == null) {
            pendingTts = segment
            tts = TextToSpeech(context) { status ->
                runOnMain {
                    if (released) return@runOnMain
                    ttsReady = status == TextToSpeech.SUCCESS
                    if (ttsReady) {
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) = Unit
                            override fun onDone(utteranceId: String?) {
                                runOnMain {
                                    if (!released && utteranceId == currentUtteranceId) {
                                        playNext()
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                runOnMain {
                                    if (!released && utteranceId == currentUtteranceId) {
                                        playNext()
                                    }
                                }
                            }
                        })
                        val queued = pendingTts
                        pendingTts = null
                        if (queued != null && gen == playbackGeneration) {
                            executeTts(queued)
                        }
                    } else {
                        pendingTts = null
                        if (gen == playbackGeneration) playNext()
                    }
                }
            }
            return
        }

        if (!ttsReady) {
            pendingTts = segment
            return
        }
        executeTts(segment)
    }

    private var currentUtteranceId: String? = null

    private fun executeTts(segment: AudioRef.TtsSegment) {
        val engine = tts ?: run {
            playNext()
            return
        }
        val locale = pickLocale(segment.lang, segment.text)
        engine.language = locale
        val utteranceId = UUID.randomUUID().toString()
        currentUtteranceId = utteranceId
        engine.speak(segment.text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private fun pickLocale(langTag: String?, text: String): Locale {
        if (!langTag.isNullOrBlank()) {
            val normalized = langTag.replace('_', '-')
            if (normalized.startsWith("ja", ignoreCase = true)) return Locale.JAPANESE
            return Locale.forLanguageTag(normalized)
        }
        val hasJapanese = text.any { ch ->
            ch in '\u3040'..'\u30FF' || ch in '\u4E00'..'\u9FFF'
        }
        return if (hasJapanese) Locale.JAPANESE else Locale.getDefault()
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post { block() }
        }
    }
}
