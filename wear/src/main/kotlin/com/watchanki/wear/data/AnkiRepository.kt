package com.watchanki.wear.data

import com.watchanki.shared.model.DeckSummary
import com.watchanki.shared.model.StudyCardPayload
import com.watchanki.wear.data.prefs.AppSettingsStore
import com.watchanki.wear.data.prefs.SyncMode
import com.watchanki.wear.data.companion.CompanionAnkiRepository
import com.watchanki.wear.data.standalone.StandaloneAnkiRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.io.File

enum class FullSyncDirection {
    DOWNLOAD_FROM_SERVER,
    UPLOAD_TO_SERVER,
}

sealed interface SyncState {
    data object Idle : SyncState
    data class Syncing(val message: String = "Syncing…") : SyncState
    data class FullSyncRequired(val reason: String) : SyncState
    data class Success(val syncedAtMs: Long, val summary: String) : SyncState
    data class Error(val message: String) : SyncState
}

data class SyncSummary(
    val deckCount: Int,
    val totalDue: Int,
    val mediaDownloaded: Int = 0,
    val message: String = "Synced",
)

interface AnkiRepository {
    val decks: Flow<List<DeckSummary>>
    val syncState: Flow<SyncState>
    val mediaSyncStatus: Flow<String?>

    suspend fun refreshDecks(): Result<List<DeckSummary>>
    suspend fun getNextCard(deckId: Long): StudyCardPayload?
    suspend fun answerCard(card: StudyCardPayload, ease: Int, timeTakenMs: Long): Result<Unit>
    suspend fun undoLastReview(): Result<StudyCardPayload?>
    suspend fun buryCard(cardId: Long): Result<Unit>
    suspend fun syncNow(): Result<SyncSummary>
    suspend fun fullSync(direction: FullSyncDirection): Result<SyncSummary>
    fun resolveMediaFile(filename: String): File?
}

@OptIn(ExperimentalCoroutinesApi::class)
class HybridAnkiRepository(
    private val settingsStore: AppSettingsStore,
    val standalone: StandaloneAnkiRepository,
    val companion: CompanionAnkiRepository,
) : AnkiRepository {

    private val syncModeFlow: Flow<SyncMode> = settingsStore.settings
        .map { it.syncMode }
        .distinctUntilChanged()
    @Volatile
    private var cachedMode: SyncMode = SyncMode.STANDALONE

    private suspend fun active(): AnkiRepository {
        val mode = syncModeFlow.firstOrNull() ?: SyncMode.STANDALONE
        cachedMode = mode
        return when (mode) {
            SyncMode.STANDALONE -> standalone
            SyncMode.ANKIDROID_COMPANION -> companion
        }
    }

    override val decks: Flow<List<DeckSummary>> = syncModeFlow.flatMapLatest { mode ->
        cachedMode = mode
        when (mode) {
            SyncMode.STANDALONE -> standalone.decks
            SyncMode.ANKIDROID_COMPANION -> companion.decks
        }
    }

    override val syncState: Flow<SyncState> = syncModeFlow.flatMapLatest { mode ->
        cachedMode = mode
        when (mode) {
            SyncMode.STANDALONE -> standalone.syncState
            SyncMode.ANKIDROID_COMPANION -> companion.syncState
        }
    }

    override val mediaSyncStatus: Flow<String?> = syncModeFlow.flatMapLatest { mode ->
        cachedMode = mode
        when (mode) {
            SyncMode.STANDALONE -> standalone.mediaSyncStatus
            SyncMode.ANKIDROID_COMPANION -> companion.mediaSyncStatus
        }
    }

    override suspend fun refreshDecks(): Result<List<DeckSummary>> = active().refreshDecks()

    override suspend fun getNextCard(deckId: Long): StudyCardPayload? = active().getNextCard(deckId)

    override suspend fun answerCard(card: StudyCardPayload, ease: Int, timeTakenMs: Long): Result<Unit> {
        val result = active().answerCard(card, ease, timeTakenMs)
        if (result.isSuccess) {
            settingsStore.incrementReviewedToday(1)
        }
        return result
    }

    override suspend fun undoLastReview(): Result<StudyCardPayload?> {
        val result = active().undoLastReview()
        if (result.isSuccess && result.getOrNull() != null) {
            settingsStore.incrementReviewedToday(-1)
        }
        return result
    }

    override suspend fun buryCard(cardId: Long): Result<Unit> = active().buryCard(cardId)

    override suspend fun syncNow(): Result<SyncSummary> = active().syncNow()

    override suspend fun fullSync(direction: FullSyncDirection): Result<SyncSummary> = active().fullSync(direction)

    override fun resolveMediaFile(filename: String): File? = when (cachedMode) {
        SyncMode.STANDALONE -> standalone.resolveMediaFile(filename)
        SyncMode.ANKIDROID_COMPANION -> companion.resolveMediaFile(filename)
    }
}
