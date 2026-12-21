package com.watchanki.wear.data.standalone

import android.content.Context
import anki.card_rendering.RenderedTemplateNode
import anki.decks.DeckTreeNode
import anki.scheduler.BuryOrSuspendCardsRequest
import anki.scheduler.CardAnswer
import anki.scheduler.SchedulingStates
import anki.sync.FullUploadOrDownloadRequest
import anki.sync.SyncAuth
import anki.sync.SyncCollectionResponse
import anki.sync.SyncLoginRequest
import com.watchanki.shared.model.DeckSummary
import com.watchanki.shared.model.RatingIntervals
import com.watchanki.shared.model.StudyCardPayload
import com.watchanki.shared.parser.CardContentParser
import com.watchanki.wear.data.FullSyncDirection
import com.watchanki.wear.data.prefs.AnkiCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.ankiweb.rsdroid.Backend
import net.ankiweb.rsdroid.BackendException
import net.ankiweb.rsdroid.BackendFactory
import java.io.File

data class MediaSyncSnapshot(
    val active: Boolean,
    val summary: String?,
    val error: String?,
)

sealed interface BackendSyncResult {
    data class NormalSuccess(
        val newEndpoint: String?,
        val serverMessage: String,
    ) : BackendSyncResult

    data class FullSyncRequired(
        val reason: String,
        val serverUsn: Int,
        val newEndpoint: String?,
        val required: SyncCollectionResponse.ChangesRequired,
    ) : BackendSyncResult
}

/**
 * Single-threaded Mutex-guarded wrapper around Anki's official Rust backend (`anki-android-backend`).
 */
class RustBackendManager(private val context: Context) {

    private val mutex = Mutex()
    private var backend: Backend? = null
    private var collectionOpen = false

    val ankiDir: File by lazy { File(context.filesDir, "anki") }
    val collectionFile: File by lazy { File(ankiDir, "collection.anki2") }
    val mediaDir: File by lazy { File(ankiDir, "collection.media") }

    private val stateCache = object : LinkedHashMap<Long, SchedulingStates>(MAX_STATE_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, SchedulingStates>?): Boolean =
            size > MAX_STATE_CACHE_SIZE
    }
    private var activeDeckId: Long = -1L
    private var lastServerUsn: Int = 0
    private var hasServerUsn: Boolean = false

    fun trimMemory() {
        if (mutex.tryLock()) {
            try {
                stateCache.clear()
            } finally {
                mutex.unlock()
            }
        }
    }

    private fun ensureNativeLibraryLoaded() {
        synchronized(NativeLibLock) {
            if (!nativeLibLoaded) {
                System.loadLibrary("rsdroid")
                nativeLibLoaded = true
            }
        }
    }

    private fun ensureOpenLocked(): Backend {
        ankiDir.mkdirs()
        mediaDir.mkdirs()
        ensureNativeLibraryLoaded()
        val existing = backend ?: BackendFactory.getBackend().also { backend = it }
        if (!collectionOpen) {
            existing.openCollection(collectionFile.absolutePath)
            collectionOpen = true
        }
        return existing
    }

    suspend fun getDecks(): List<DeckSummary> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val be = ensureOpenLocked()
            val nowSecs = (System.currentTimeMillis() / 1000L).coerceAtLeast(1L)
            val root = be.deckTree(nowSecs)
            val result = mutableListOf<DeckSummary>()
            flattenDeckTree(root, depth = 0, parentPath = "", out = result)
            result
        }
    }

    private fun flattenDeckTree(
        node: DeckTreeNode,
        depth: Int,
        parentPath: String,
        out: MutableList<DeckSummary>,
    ) {
        val isSyntheticRoot = node.deckId == 0L || node.name.isBlank()
        val fullName = when {
            isSyntheticRoot -> ""
            parentPath.isEmpty() -> node.name
            else -> "$parentPath::${node.name}"
        }
        if (!isSyntheticRoot) {
            val shortName = node.name.substringAfterLast("::")
            out += DeckSummary(
                id = node.deckId,
                name = fullName,
                shortName = shortName,
                depth = depth,
                newCount = node.newCount,
                learnCount = node.learnCount,
                reviewCount = node.reviewCount,
            )
        }
        val childDepth = if (isSyntheticRoot) 0 else depth + 1
        node.childrenList.forEach { child ->
            flattenDeckTree(child, childDepth, fullName, out)
        }
    }

    suspend fun getNextCard(deckId: Long): StudyCardPayload? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val be = ensureOpenLocked()
            if (deckId > 0L && deckId != activeDeckId) {
                be.setCurrentDeck(deckId)
                activeDeckId = deckId
            }
            val queued = try {
                be.getQueuedCards(1, false)
            } catch (_: BackendException.BackendSchedulerUpgradeRequiredException) {
                be.upgradeScheduler()
                be.getQueuedCards(1, false)
            }
            val entry = queued.cardsList.firstOrNull() ?: return@withLock null
            val card = entry.card
            val states = entry.states
            stateCache[card.id] = states

            val rendered = be.renderExistingCard(card.id, false, false)
            val frontHtml = joinRenderedNodes(rendered.questionNodesList)
            val backHtml = joinRenderedNodes(rendered.answerNodesList)
            val labels = runCatching { be.describeNextStates(states) }.getOrDefault(emptyList())
            val intervals = RatingIntervals(
                again = labels.getOrElse(0) { "" },
                hard = labels.getOrElse(1) { "" },
                good = labels.getOrElse(2) { "" },
                easy = labels.getOrElse(3) { "" },
            )
            val mediaFiles = CardContentParser.extractMediaFilenames(frontHtml, backHtml)

            StudyCardPayload(
                cardId = card.id,
                noteId = card.noteId,
                cardOrd = card.templateIdx,
                deckId = card.deckId,
                frontHtml = frontHtml,
                backHtml = backHtml,
                intervalLabels = intervals,
                mediaFilenames = mediaFiles,
                buttonCount = 4,
            )
        }
    }

    suspend fun answerCard(cardId: Long, ease: Int, timeTakenMs: Long) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val be = ensureOpenLocked()
            var states = stateCache[cardId]
            if (states == null) {
                val queued = be.getQueuedCards(1, false)
                val match = queued.cardsList.firstOrNull { it.card.id == cardId }
                states = match?.states ?: error("Scheduling state unavailable for card $cardId")
            }

            val (rating, newState) = when (ease) {
                1 -> CardAnswer.Rating.AGAIN to states.again
                2 -> CardAnswer.Rating.HARD to states.hard
                3 -> CardAnswer.Rating.GOOD to states.good
                4 -> CardAnswer.Rating.EASY to states.easy
                else -> CardAnswer.Rating.GOOD to states.good
            }

            val answer = CardAnswer.newBuilder()
                .setCardId(cardId)
                .setCurrentState(states.current)
                .setNewState(newState)
                .setRating(rating)
                .setAnsweredAtMillis(System.currentTimeMillis())
                .setMillisecondsTaken(timeTakenMs.coerceIn(0L, 60_000L).toInt())
                .build()

            be.answerCard(answer)
            stateCache.remove(cardId)
        }
    }

    suspend fun undoLastReview(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val be = ensureOpenLocked()
            val changes = be.undo()
            changes.operation.isNotBlank() || true
        }
    }

    suspend fun buryCard(cardId: Long) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val be = ensureOpenLocked()
            be.buryOrSuspendCards(
                listOf(cardId),
                emptyList(),
                BuryOrSuspendCardsRequest.Mode.BURY_USER,
            )
            stateCache.remove(cardId)
        }
    }

    suspend fun login(
        username: String,
        password: String,
        customEndpoint: String?,
    ): AnkiCredentials = withContext(Dispatchers.IO) {
        mutex.withLock {
            val be = ensureOpenLocked()
            val req = SyncLoginRequest.newBuilder()
                .setUsername(username.trim())
                .setPassword(password)
                .apply {
                    if (!customEndpoint.isNullOrBlank()) {
                        setEndpoint(customEndpoint.trim())
                    }
                }
                .build()
            val auth = be.syncLogin(req)
            AnkiCredentials(
                username = username.trim(),
                hkey = auth.hkey,
                syncEndpoint = if (auth.hasEndpoint() && auth.endpoint.isNotBlank()) {
                    auth.endpoint
                } else {
                    customEndpoint?.trim()?.takeIf { it.isNotBlank() }
                },
            )
        }
    }

    suspend fun syncCollection(credentials: AnkiCredentials): BackendSyncResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val be = ensureOpenLocked()
            val auth = buildSyncAuth(credentials)
            val response = be.syncCollection(auth, false)
            lastServerUsn = response.serverMediaUsn
            hasServerUsn = true
            val newEndpoint = if (response.hasNewEndpoint() && response.newEndpoint.isNotBlank()) {
                response.newEndpoint
            } else null

            when (response.required) {
                SyncCollectionResponse.ChangesRequired.FULL_SYNC,
                SyncCollectionResponse.ChangesRequired.FULL_DOWNLOAD,
                SyncCollectionResponse.ChangesRequired.FULL_UPLOAD,
                -> BackendSyncResult.FullSyncRequired(
                    reason = response.serverMessage.ifBlank {
                        "Collection requires a one-way full sync (${response.required.name.lowercase().replace('_', ' ')})."
                    },
                    serverUsn = response.serverMediaUsn,
                    newEndpoint = newEndpoint,
                    required = response.required,
                )

                else -> {
                    // Kick off media sync safely without blocking indefinitely.
                    val mediaAuth = if (newEndpoint != null) {
                        buildSyncAuth(credentials.copy(syncEndpoint = newEndpoint))
                    } else auth
                    runCatching { be.syncMedia(mediaAuth) }
                    BackendSyncResult.NormalSuccess(
                        newEndpoint = newEndpoint,
                        serverMessage = response.serverMessage,
                    )
                }
            }
        }
    }

    suspend fun fullSync(
        credentials: AnkiCredentials,
        direction: FullSyncDirection,
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val be = ensureOpenLocked()
            val auth = buildSyncAuth(credentials)
            val request = FullUploadOrDownloadRequest.newBuilder()
                .setAuth(auth)
                .setUpload(direction == FullSyncDirection.UPLOAD_TO_SERVER)
                .apply {
                    if (hasServerUsn) {
                        setServerUsn(lastServerUsn)
                    }
                }
                .build()
            be.fullUploadOrDownload(request)
            // After a full download, clear cached scheduling states.
            stateCache.clear()
            activeDeckId = -1L
            if (!hasServerUsn) {
                runCatching { be.syncMedia(auth) }
            }
        }
    }

    suspend fun pollMediaSyncStatus(): MediaSyncSnapshot = withContext(Dispatchers.IO) {
        try {
            val resp = mutex.withLock { ensureOpenLocked().mediaSyncStatus() }
            if (!resp.active) {
                MediaSyncSnapshot(active = false, summary = null, error = null)
            } else {
                val p = if (resp.hasProgress()) resp.progress else null
                val parts = buildList {
                    p?.added?.takeIf { it.isNotBlank() }?.let { add(it) }
                    p?.checked?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
                val summary = if (parts.isNotEmpty()) {
                    "Media: ${parts.joinToString(" · ")}"
                } else {
                    "Syncing media…"
                }
                MediaSyncSnapshot(active = true, summary = summary, error = null)
            }
        } catch (err: Exception) {
            MediaSyncSnapshot(active = false, summary = null, error = err.message ?: "Media sync error")
        }
    }

    suspend fun awaitMediaSync(maxWaitMs: Long = 8_000L) = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < maxWaitMs) {
            val active = mutex.withLock {
                runCatching { ensureOpenLocked().mediaSyncStatus().active }.getOrDefault(false)
            }
            if (!active) break
            delay(350L)
        }
    }

    fun resolveMediaFile(filename: String): File? {
        val safeName = File(filename).name
        val file = File(mediaDir, safeName)
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    private fun buildSyncAuth(credentials: AnkiCredentials): SyncAuth =
        SyncAuth.newBuilder()
            .setHkey(credentials.hkey)
            .apply {
                if (!credentials.syncEndpoint.isNullOrBlank()) {
                    setEndpoint(credentials.syncEndpoint)
                }
            }
            .build()

    private fun joinRenderedNodes(nodes: List<RenderedTemplateNode>): String = buildString {
        nodes.forEach { node ->
            when (node.valueCase) {
                RenderedTemplateNode.ValueCase.TEXT -> append(node.text)
                RenderedTemplateNode.ValueCase.REPLACEMENT -> append(node.replacement.currentText)
                else -> Unit
            }
        }
    }

    private companion object {
        const val MAX_STATE_CACHE_SIZE = 16
        val NativeLibLock = Any()
        @Volatile
        var nativeLibLoaded = false
    }
}
