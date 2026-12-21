package com.watchanki.wear.data.companion

import android.content.Context
import com.watchanki.shared.model.DeckSummary
import com.watchanki.shared.model.ReviewSubmission
import com.watchanki.shared.model.StudyCardPayload
import com.watchanki.shared.model.SyncSnapshot
import com.watchanki.shared.protocol.WearDataPaths
import com.watchanki.wear.data.AnkiRepository
import com.watchanki.wear.data.FullSyncDirection
import com.watchanki.wear.data.SyncState
import com.watchanki.wear.data.SyncSummary
import com.watchanki.wear.data.prefs.AppSettingsStore
import com.watchanki.wear.widget.WidgetRefreshHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream

class CompanionAnkiRepository(
    private val context: Context,
    private val dataLayerClient: WearDataLayerClient,
    private val settingsStore: AppSettingsStore,
) : AnkiRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val cacheDir: File by lazy { File(context.filesDir, "companion_cache") }
    val mediaDir: File by lazy { File(context.filesDir, "companion_media") }
    private val snapshotFile by lazy { File(cacheDir, "snapshot.json") }
    private val queueFile by lazy { File(cacheDir, "queue.json") }
    private val pendingReviewsFile by lazy { File(cacheDir, "pending_reviews.json") }

    private val _decks = MutableStateFlow<List<DeckSummary>>(emptyList())
    override val decks: Flow<List<DeckSummary>> = _decks.asStateFlow()

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    override val syncState: Flow<SyncState> = _syncState.asStateFlow()

    override val mediaSyncStatus: Flow<String?> = MutableStateFlow<String?>(null).asStateFlow()

    private var loaded = false
    private val queueCache = mutableListOf<StudyCardPayload>()
    private val pendingReviews = mutableListOf<ReviewSubmission>()
    private val undoStack = ArrayDeque<StudyCardPayload>()

    private fun ensureLoadedLocked() {
        if (loaded) return
        cacheDir.mkdirs()
        mediaDir.mkdirs()
        loadSnapshot()?.decks?.let { _decks.value = it }
        queueCache.clear()
        queueCache.addAll(loadQueue())
        pendingReviews.clear()
        pendingReviews.addAll(loadPendingReviews())
        loaded = true
    }

    override suspend fun refreshDecks(): Result<List<DeckSummary>> = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            val loadedDecks = loadSnapshot()?.decks ?: _decks.value
            _decks.value = loadedDecks
            Result.success(loadedDecks)
        }
    }

    override suspend fun getNextCard(deckId: Long): StudyCardPayload? = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            queueCache.firstOrNull { deckId <= 0L || it.deckId == deckId }
        }
    }

    override suspend fun answerCard(
        card: StudyCardPayload,
        ease: Int,
        timeTakenMs: Long,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            val submission = ReviewSubmission(
                cardId = card.cardId,
                noteId = card.noteId,
                cardOrd = card.cardOrd,
                ease = ease,
                timeTakenMs = timeTakenMs,
                timestampMs = System.currentTimeMillis(),
                buttonCount = card.buttonCount,
            )

            // Remove card from local queue (or move to end if Again = 1).
            queueCache.removeAll { it.cardId == card.cardId }
            if (ease == 1) {
                queueCache.add(card)
            }
            saveQueue(queueCache)
            undoStack.addLast(card)

            // Decrement deck count optimistically.
            if (ease != 1) {
                _decks.value = _decks.value.map { deck ->
                    if (deck.id == card.deckId && deck.totalDue > 0) {
                        when {
                            deck.learnCount > 0 -> deck.copy(learnCount = deck.learnCount - 1)
                            deck.reviewCount > 0 -> deck.copy(reviewCount = deck.reviewCount - 1)
                            else -> deck.copy(newCount = (deck.newCount - 1).coerceAtLeast(0))
                        }
                    } else deck
                }
            }

            // Deliver immediately if phone is reachable; otherwise buffer offline.
            val sent = dataLayerClient.sendReview(submission)
            if (sent.isFailure) {
                pendingReviews += submission
                savePendingReviews(pendingReviews)
            }

            WidgetRefreshHelper.requestRefreshDebounced(context)
            Result.success(Unit)
        }
    }

    override suspend fun undoLastReview(): Result<StudyCardPayload?> = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            val previous = undoStack.removeLastOrNull() ?: return@withLock Result.success(null)
            queueCache.removeAll { it.cardId == previous.cardId }
            queueCache.add(0, previous)
            saveQueue(queueCache)
            if (pendingReviews.isNotEmpty() && pendingReviews.last().cardId == previous.cardId) {
                pendingReviews.removeAt(pendingReviews.lastIndex)
                savePendingReviews(pendingReviews)
            } else {
                dataLayerClient.sendUndo()
            }
            WidgetRefreshHelper.requestRefreshDebounced(context)
            Result.success(previous)
        }
    }

    override suspend fun buryCard(cardId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            queueCache.removeAll { it.cardId == cardId }
            saveQueue(queueCache)
            Result.success(Unit)
        }
    }

    override suspend fun syncNow(): Result<SyncSummary> = withContext(Dispatchers.IO) {
        _syncState.value = SyncState.Syncing("Requesting AnkiDroid sync…")
        flushPendingReviews()
        val req = dataLayerClient.requestSync()
        if (req.isFailure) {
            val msg = req.exceptionOrNull()?.message ?: "Phone companion unavailable"
            _syncState.value = SyncState.Error(msg)
            return@withContext Result.failure(req.exceptionOrNull() ?: IllegalStateException(msg))
        }
        val decks = _decks.value
        val summary = SyncSummary(
            deckCount = decks.size,
            totalDue = decks.sumOf { it.totalDue },
            message = "Requested refresh from phone",
        )
        _syncState.value = SyncState.Success(System.currentTimeMillis(), summary.message)
        Result.success(summary)
    }

    override suspend fun fullSync(direction: FullSyncDirection): Result<SyncSummary> = syncNow()

    override fun resolveMediaFile(filename: String): File? {
        val safeName = File(filename).name
        val candidate = File(mediaDir, safeName)
        return candidate.takeIf { it.exists() && it.length() > 0L }
    }

    suspend fun onSnapshotReceived(snapshotJson: String) = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = json.decodeFromString<SyncSnapshot>(snapshotJson)
            mutex.withLock {
                ensureLoadedLocked()
                snapshotFile.writeText(snapshotJson)
                _decks.value = snapshot.decks
            }
            settingsStore.setLastSyncedAtMs(snapshot.syncedAtMs)
            _syncState.value = SyncState.Success(
                snapshot.syncedAtMs,
                "${snapshot.totalDue} due from AnkiDroid",
            )
            WidgetRefreshHelper.refreshAll(context)
        }
    }

    suspend fun onQueueReceived(queueJson: String) = withContext(Dispatchers.IO) {
        runCatching {
            val cards = json.decodeFromString<List<StudyCardPayload>>(queueJson)
            mutex.withLock {
                ensureLoadedLocked()
                queueCache.clear()
                queueCache.addAll(cards)
                saveQueue(queueCache)
            }
        }
    }

    suspend fun saveIncomingMedia(path: String, inputStream: InputStream) = withContext(Dispatchers.IO) {
        val rawName = path.removePrefix(WearDataPaths.MEDIA_PREFIX)
        val safeName = File(rawName).name
        if (safeName.isBlank()) return@withContext
        mediaDir.mkdirs()
        val target = File(mediaDir, safeName)
        val temp = File(mediaDir, "$safeName.tmp")
        runCatching {
            inputStream.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            }
            temp.renameTo(target)
        }.onFailure {
            temp.delete()
        }
    }

    private suspend fun flushPendingReviews() {
        val toSend = mutex.withLock {
            ensureLoadedLocked()
            pendingReviews.toList()
        }
        if (toSend.isEmpty()) return
        val remaining = mutableListOf<ReviewSubmission>()
        for (review in toSend) {
            if (dataLayerClient.sendReview(review).isFailure) {
                remaining += review
            }
        }
        mutex.withLock {
            pendingReviews.clear()
            pendingReviews.addAll(remaining)
            savePendingReviews(pendingReviews)
        }
    }

    private fun loadSnapshot(): SyncSnapshot? = runCatching {
        if (!snapshotFile.exists()) return null
        json.decodeFromString<SyncSnapshot>(snapshotFile.readText())
    }.getOrNull()

    private fun loadQueue(): List<StudyCardPayload> = runCatching {
        if (!queueFile.exists()) return emptyList()
        json.decodeFromString<List<StudyCardPayload>>(queueFile.readText())
    }.getOrDefault(emptyList())

    private fun saveQueue(cards: List<StudyCardPayload>) {
        runCatching { queueFile.writeText(json.encodeToString(cards)) }
    }

    private fun loadPendingReviews(): List<ReviewSubmission> = runCatching {
        if (!pendingReviewsFile.exists()) return emptyList()
        json.decodeFromString<List<ReviewSubmission>>(pendingReviewsFile.readText())
    }.getOrDefault(emptyList())

    private fun savePendingReviews(reviews: List<ReviewSubmission>) {
        runCatching { pendingReviewsFile.writeText(json.encodeToString(reviews)) }
    }
}
