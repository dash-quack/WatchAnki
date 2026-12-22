package com.watchanki.wear.ui.decks

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.watchanki.shared.model.DeckSummary
import com.watchanki.wear.data.AnkiRepository
import com.watchanki.wear.data.FullSyncDirection
import com.watchanki.wear.data.SyncState
import com.watchanki.wear.data.prefs.AppSettingsStore
import com.watchanki.wear.data.prefs.SecureCredentialStore
import com.watchanki.wear.data.prefs.SyncMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class DeckListItem(
    val deck: DeckSummary,
    val hasChildren: Boolean,
    val isCollapsed: Boolean,
    val hiddenSubdeckCount: Int = 0,
)

/**
 * Filters a flat deck list into visible rows based on [collapsedDeckIds].
 *
 * Strictly checks `"::"` boundaries so sibling decks sharing a string prefix
 * (e.g., `Jap` vs `Japanese`) never collide, and preserves nested collapse state
 * when an outer ancestor is collapsed and later expanded.
 */
fun buildVisibleDeckItems(
    decks: List<DeckSummary>,
    collapsedDeckIds: Set<Long>,
): List<DeckListItem> {
    if (decks.isEmpty()) return emptyList()

    val descendantCounts = HashMap<String, Int>()
    for (deck in decks) {
        val name = deck.name
        var idx = name.indexOf("::")
        while (idx >= 0) {
            val ancestor = name.substring(0, idx)
            descendantCounts[ancestor] = (descendantCounts[ancestor] ?: 0) + 1
            idx = name.indexOf("::", idx + 2)
        }
    }

    val collapsedNames: Set<String> = if (collapsedDeckIds.isEmpty()) {
        emptySet()
    } else {
        decks.asSequence()
            .filter { it.id in collapsedDeckIds }
            .map { it.name }
            .toHashSet()
    }

    val visible = ArrayList<DeckListItem>(decks.size)
    for (deck in decks) {
        if (collapsedNames.isNotEmpty()) {
            val name = deck.name
            var hidden = false
            var idx = name.indexOf("::")
            while (idx >= 0) {
                if (name.substring(0, idx) in collapsedNames) {
                    hidden = true
                    break
                }
                idx = name.indexOf("::", idx + 2)
            }
            if (hidden) continue
        }

        val descendantCount = descendantCounts[deck.name] ?: 0
        val hasChildren = descendantCount > 0
        val isCollapsed = hasChildren && deck.id in collapsedDeckIds
        visible.add(
            DeckListItem(
                deck = deck,
                hasChildren = hasChildren,
                isCollapsed = isCollapsed,
                hiddenSubdeckCount = if (isCollapsed) descendantCount else 0,
            ),
        )
    }
    return visible
}

@Immutable
data class DeckListUiState(
    val decks: List<DeckSummary> = emptyList(),
    val visibleDecks: List<DeckListItem> = emptyList(),
    val totalDue: Int = 0,
    val syncState: SyncState = SyncState.Idle,
    val mediaSyncMessage: String? = null,
    val syncMode: SyncMode = SyncMode.STANDALONE,
    val lastSyncedAtMs: Long = 0L,
    val isAuthenticated: Boolean = false,
    val username: String? = null,
)

private data class DeckSettingsSlice(
    val syncMode: SyncMode,
    val lastSyncedAtMs: Long,
    val collapsedDeckIds: Set<Long>,
)

class DeckListViewModel(
    private val repository: AnkiRepository,
    private val settingsStore: AppSettingsStore,
    credentialStore: SecureCredentialStore,
) : ViewModel() {

    private val settingsSliceFlow = settingsStore.settings
        .map { DeckSettingsSlice(it.syncMode, it.lastSyncedAtMs, it.collapsedDeckIds) }
        .distinctUntilChanged()

    val uiState: StateFlow<DeckListUiState> = combine(
        repository.decks,
        repository.syncState,
        repository.mediaSyncStatus,
        settingsSliceFlow,
        credentialStore.credentials,
    ) { decks, syncState, mediaMsg, slice, creds ->
        val totalDue = decks.filter { it.depth == 0 }.ifEmpty { decks }.sumOf { it.totalDue }
        val visibleDecks = buildVisibleDeckItems(decks, slice.collapsedDeckIds)
        DeckListUiState(
            decks = decks,
            visibleDecks = visibleDecks,
            totalDue = totalDue,
            syncState = syncState,
            mediaSyncMessage = mediaMsg,
            syncMode = slice.syncMode,
            lastSyncedAtMs = slice.lastSyncedAtMs,
            isAuthenticated = creds != null,
            username = creds?.username,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DeckListUiState(),
    )

    init {
        refreshDecks()
    }

    fun refreshDecks() {
        viewModelScope.launch { repository.refreshDecks() }
    }

    fun toggleDeckCollapsed(deckId: Long) {
        viewModelScope.launch { settingsStore.toggleDeckCollapsed(deckId) }
    }

    fun syncNow() {
        viewModelScope.launch { repository.syncNow() }
    }

    fun confirmFullSync(direction: FullSyncDirection) {
        viewModelScope.launch { repository.fullSync(direction) }
    }

    class Factory(
        private val repository: AnkiRepository,
        private val settingsStore: AppSettingsStore,
        private val credentialStore: SecureCredentialStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DeckListViewModel(repository, settingsStore, credentialStore) as T
    }
}
