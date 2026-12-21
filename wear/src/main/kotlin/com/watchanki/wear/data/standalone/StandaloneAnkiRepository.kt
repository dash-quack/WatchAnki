package com.watchanki.wear.data.standalone

import android.content.Context
import android.util.Log
import anki.sync.SyncCollectionResponse
import com.watchanki.shared.model.DeckSummary
import com.watchanki.shared.model.StudyCardPayload
import com.watchanki.wear.data.AnkiRepository
import com.watchanki.wear.data.FullSyncDirection
import com.watchanki.wear.data.SyncState
import com.watchanki.wear.data.SyncSummary
import com.watchanki.wear.data.prefs.AppSettingsStore
import com.watchanki.wear.data.prefs.SecureCredentialStore
import com.watchanki.wear.widget.WidgetRefreshHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class StandaloneAnkiRepository(
    private val context: Context,
    private val backendManager: RustBackendManager,
    private val credentialStore: SecureCredentialStore,
    private val settingsStore: AppSettingsStore,
) : AnkiRepository {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaPollJob: Job? = null
    private var deckRefreshJob: Job? = null

    private val _decks = MutableStateFlow<List<DeckSummary>>(emptyList())
    override val decks: Flow<List<DeckSummary>> = _decks.asStateFlow()

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    override val syncState: Flow<SyncState> = _syncState.asStateFlow()

    private val _mediaSyncStatus = MutableStateFlow<String?>(null)
    override val mediaSyncStatus: Flow<String?> = _mediaSyncStatus.asStateFlow()

    val isAuthenticated: Boolean
        get() = credentialStore.isAuthenticated

    override suspend fun refreshDecks(): Result<List<DeckSummary>> = runCatching {
        val loaded = backendManager.getDecks()
        _decks.value = loaded
        loaded
    }.onFailure { err ->
        Log.e(TAG, "refreshDecks failed", err)
    }

    override suspend fun getNextCard(deckId: Long): StudyCardPayload? = runCatching {
        backendManager.getNextCard(deckId)
    }.onFailure { err ->
        Log.e(TAG, "getNextCard($deckId) failed", err)
    }.getOrNull()

    override suspend fun answerCard(
        card: StudyCardPayload,
        ease: Int,
        timeTakenMs: Long,
    ): Result<Unit> = runCatching {
        backendManager.answerCard(card.cardId, ease, timeTakenMs)
        refreshDecksInBackground()
        WidgetRefreshHelper.requestRefreshDebounced(context)
    }

    override suspend fun undoLastReview(): Result<StudyCardPayload?> = runCatching {
        backendManager.undoLastReview()
        val restored = backendManager.getNextCard(0L)
        refreshDecksInBackground()
        WidgetRefreshHelper.requestRefreshDebounced(context)
        restored
    }

    override suspend fun buryCard(cardId: Long): Result<Unit> = runCatching {
        backendManager.buryCard(cardId)
        refreshDecksInBackground()
        WidgetRefreshHelper.requestRefreshDebounced(context)
    }

    private fun refreshDecksInBackground() {
        deckRefreshJob?.cancel()
        deckRefreshJob = repoScope.launch {
            runCatching { backendManager.getDecks() }
                .onSuccess { _decks.value = it }
                .onFailure { Log.e(TAG, "background refreshDecks failed", it) }
        }
    }

    suspend fun login(
        username: String,
        password: String,
        customEndpoint: String?,
    ): Result<Unit> = runCatching {
        _syncState.value = SyncState.Syncing("Signing in…")
        val creds = backendManager.login(username, password, customEndpoint)
        credentialStore.save(creds.username, creds.hkey, creds.syncEndpoint)
        _syncState.value = SyncState.Idle
    }.onFailure { err ->
        Log.e(TAG, "login failed", err)
        _syncState.value = SyncState.Error(err.message ?: "Sign-in failed")
    }

    fun triggerSyncInBackground() {
        repoScope.launch {
            syncNow()
        }
    }

    fun signOut() {
        mediaPollJob?.cancel()
        mediaPollJob = null
        _mediaSyncStatus.value = null
        credentialStore.clear()
        _syncState.value = SyncState.Idle
    }

    override suspend fun syncNow(): Result<SyncSummary> = runCatching {
        val creds = credentialStore.get()
            ?: error("Sign in to AnkiWeb or send credentials from the phone companion.")
        _syncState.value = SyncState.Syncing("Syncing collection…")
        when (val result = backendManager.syncCollection(creds)) {
            is BackendSyncResult.FullSyncRequired -> {
                if (result.newEndpoint != null) {
                    credentialStore.save(creds.username, creds.hkey, result.newEndpoint)
                }
                if (result.required == SyncCollectionResponse.ChangesRequired.FULL_DOWNLOAD) {
                    return fullSync(FullSyncDirection.DOWNLOAD_FROM_SERVER)
                }
                _syncState.value = SyncState.FullSyncRequired(result.reason)
                error(result.reason)
            }

            is BackendSyncResult.NormalSuccess -> {
                if (result.newEndpoint != null) {
                    credentialStore.save(creds.username, creds.hkey, result.newEndpoint)
                }
                publishSyncedDecks()
            }
        }
    }.onFailure { err ->
        Log.e(TAG, "syncNow failed", err)
        if (_syncState.value !is SyncState.FullSyncRequired) {
            _syncState.value = SyncState.Error(err.message ?: "Sync failed")
        }
    }

    override suspend fun fullSync(direction: FullSyncDirection): Result<SyncSummary> = runCatching {
        val creds = credentialStore.get() ?: error("Not signed in")
        val label = if (direction == FullSyncDirection.DOWNLOAD_FROM_SERVER) {
            "Downloading from AnkiWeb…"
        } else {
            "Uploading to AnkiWeb…"
        }
        _syncState.value = SyncState.Syncing(label)
        backendManager.fullSync(creds, direction)
        publishSyncedDecks(prefix = "Full sync complete")
    }.onFailure { err ->
        Log.e(TAG, "fullSync($direction) failed", err)
        _syncState.value = SyncState.Error(err.message ?: "Full sync failed")
    }

    private suspend fun publishSyncedDecks(prefix: String? = null): SyncSummary {
        val updatedDecks = backendManager.getDecks()
        _decks.value = updatedDecks
        val now = System.currentTimeMillis()
        settingsStore.setLastSyncedAtMs(now)
        WidgetRefreshHelper.refreshAll(context)
        val totalDue = topLevelDue(updatedDecks)
        val message = if (prefix != null) {
            "$prefix ($totalDue due)"
        } else {
            "$totalDue due · ${updatedDecks.size} decks"
        }
        val summary = SyncSummary(
            deckCount = updatedDecks.size,
            totalDue = totalDue,
            message = message,
        )
        _syncState.value = SyncState.Success(now, summary.message)
        startMonitoringMediaSync()
        return summary
    }

    private fun startMonitoringMediaSync() {
        mediaPollJob?.cancel()
        mediaPollJob = repoScope.launch {
            var attempts = 0
            while (attempts < MAX_MEDIA_POLL_ATTEMPTS) {
                attempts += 1
                val snap = backendManager.pollMediaSyncStatus()
                if (!snap.active) {
                    if (snap.error != null) {
                        Log.e(TAG, "Media sync error: ${snap.error}")
                    }
                    _mediaSyncStatus.value = null
                    break
                }
                _mediaSyncStatus.value = snap.summary ?: "Syncing media…"
                delay(MEDIA_POLL_INTERVAL_MS)
            }
            if (attempts >= MAX_MEDIA_POLL_ATTEMPTS) {
                _mediaSyncStatus.value = null
            }
        }
    }

    private fun topLevelDue(decks: List<DeckSummary>): Int =
        decks.filter { it.depth == 0 }.ifEmpty { decks }.sumOf { it.totalDue }

    override fun resolveMediaFile(filename: String): File? = backendManager.resolveMediaFile(filename)

    private companion object {
        const val TAG = "WatchAnki"
        const val MEDIA_POLL_INTERVAL_MS = 1_500L
        const val MAX_MEDIA_POLL_ATTEMPTS = 200 // 5 min safety cap
    }
}
