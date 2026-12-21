package com.watchanki.wear.ui.study

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.watchanki.shared.model.DeckSummary
import com.watchanki.shared.model.StudyCardPayload
import com.watchanki.shared.parser.CardContentParser
import com.watchanki.shared.parser.ParsedCardContent
import com.watchanki.wear.data.AnkiRepository
import com.watchanki.wear.data.prefs.AppSettings
import com.watchanki.wear.data.prefs.AppSettingsStore
import com.watchanki.wear.gesture.GestureAction
import com.watchanki.wear.gesture.GestureDispatcher
import com.watchanki.wear.gesture.GestureInput
import com.watchanki.wear.gesture.GestureMappingConfig
import com.watchanki.wear.gesture.WristSide
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Subset of [AppSettings] relevant to active study so unrelated changes
 * (such as `reviewedToday`, `lastSyncedAtMs`, or `syncMode`) never recompose StudyScreen.
 */
@Immutable
data class StudySettings(
    val hideHardAndEasy: Boolean = true,
    val autoPlayAudioFront: Boolean = true,
    val autoPlayAudioBack: Boolean = true,
    val keepScreenOnStudying: Boolean = true,
    val wristSide: WristSide = WristSide.LEFT,
    val imuGesturesEnabled: Boolean = true,
    val wearOsNativeGesturesEnabled: Boolean = true,
    val pinchThreshold: Float = 4.2f,
    val doublePinchWindowMs: Long = 380L,
    val wristTurnThresholdRadS: Float = 5.2f,
    val gestureMapping: GestureMappingConfig = GestureMappingConfig(),
)

fun AppSettings.toStudySettings(): StudySettings = StudySettings(
    hideHardAndEasy = hideHardAndEasy,
    autoPlayAudioFront = autoPlayAudioFront,
    autoPlayAudioBack = autoPlayAudioBack,
    keepScreenOnStudying = keepScreenOnStudying,
    wristSide = wristSide,
    imuGesturesEnabled = imuGesturesEnabled,
    wearOsNativeGesturesEnabled = wearOsNativeGesturesEnabled,
    pinchThreshold = pinchThreshold,
    doublePinchWindowMs = doublePinchWindowMs,
    wristTurnThresholdRadS = wristTurnThresholdRadS,
    gestureMapping = gestureMapping,
)

@Immutable
data class StudyUiState(
    val deck: DeckSummary? = null,
    val card: StudyCardPayload? = null,
    val parsedFront: ParsedCardContent? = null,
    val parsedBack: ParsedCardContent? = null,
    val resolvedImages: Map<String, File> = emptyMap(),
    val isBackVisible: Boolean = false,
    val isLoading: Boolean = true,
    val settings: StudySettings = StudySettings(),
    val statusMessage: String? = null,
    val lastGestureAction: GestureAction? = null,
    val lastGestureActionSeq: Int = 0,
    val autoPlayTriggerSeq: Int = 0,
)

private data class StudySessionState(
    val card: StudyCardPayload? = null,
    val parsedFront: ParsedCardContent? = null,
    val parsedBack: ParsedCardContent? = null,
    val resolvedImages: Map<String, File> = emptyMap(),
    val isBackVisible: Boolean = false,
    val isLoading: Boolean = true,
    val statusMessage: String? = null,
    val lastGestureAction: GestureAction? = null,
    val lastGestureActionSeq: Int = 0,
    val autoPlayTriggerSeq: Int = 0,
)

private data class PreparedCard(
    val card: StudyCardPayload,
    val parsedFront: ParsedCardContent,
    val parsedBack: ParsedCardContent,
    val resolvedImages: Map<String, File>,
)

class StudyViewModel(
    private val deckId: Long,
    private val repository: AnkiRepository,
    settingsFlow: Flow<AppSettings>,
    private val gestureDispatcher: GestureDispatcher,
    private val parseDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    constructor(
        deckId: Long,
        repository: AnkiRepository,
        settingsStore: AppSettingsStore,
        gestureDispatcher: GestureDispatcher,
        parseDispatcher: CoroutineDispatcher = Dispatchers.Default,
    ) : this(deckId, repository, settingsStore.settings, gestureDispatcher, parseDispatcher)

    private val sessionState = MutableStateFlow(StudySessionState())
    private var cardShownAtMs: Long = 0L
    private var inFlightAction = false

    private val deckFlow = repository.decks
        .map { decks -> decks.firstOrNull { it.id == deckId } }
        .distinctUntilChanged()

    private val studySettingsFlow = settingsFlow
        .map { it.toStudySettings() }
        .distinctUntilChanged()

    val uiState: StateFlow<StudyUiState> = combine(
        deckFlow,
        studySettingsFlow,
        sessionState,
    ) { deck, settings, session ->
        StudyUiState(
            deck = deck,
            card = session.card,
            parsedFront = session.parsedFront,
            parsedBack = session.parsedBack,
            resolvedImages = session.resolvedImages,
            isBackVisible = session.isBackVisible,
            isLoading = session.isLoading,
            settings = settings,
            statusMessage = session.statusMessage,
            lastGestureAction = session.lastGestureAction,
            lastGestureActionSeq = session.lastGestureActionSeq,
            autoPlayTriggerSeq = session.autoPlayTriggerSeq,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudyUiState(),
    )

    init {
        loadNextCard(showSpinnerIfEmpty = true)
    }

    fun loadNextCard(showSpinnerIfEmpty: Boolean = false) {
        viewModelScope.launch {
            if (showSpinnerIfEmpty && sessionState.value.card == null) {
                sessionState.update { it.copy(isLoading = true, statusMessage = null) }
            }
            val next = repository.getNextCard(deckId)
            val prepared = next?.let { prepareCard(it) }
            applyPreparedCard(prepared, statusMessage = null)
        }
    }

    fun showAnswer() {
        sessionState.update { current ->
            if (current.card == null || current.isBackVisible) current
            else current.copy(
                isBackVisible = true,
                autoPlayTriggerSeq = current.autoPlayTriggerSeq + 1,
            )
        }
    }

    fun answer(ease: Int) {
        val card = sessionState.value.card ?: return
        if (inFlightAction) return
        inFlightAction = true
        val elapsed = (System.currentTimeMillis() - cardShownAtMs).coerceAtLeast(250L)
        viewModelScope.launch {
            try {
                val safeEase = if (uiState.value.settings.hideHardAndEasy && (ease == 2 || ease == 4)) {
                    3
                } else ease
                val failureMsg = repository.answerCard(card, safeEase, elapsed)
                    .exceptionOrNull()?.let { it.message ?: "Failed to save review" }
                val next = repository.getNextCard(deckId)
                val prepared = next?.let { prepareCard(it) }
                applyPreparedCard(prepared, statusMessage = failureMsg)
            } finally {
                inFlightAction = false
            }
        }
    }

    fun undo() {
        if (inFlightAction) return
        inFlightAction = true
        viewModelScope.launch {
            try {
                repository.undoLastReview()
                    .onSuccess { restored ->
                        if (restored != null) {
                            val prepared = prepareCard(restored)
                            applyPreparedCard(prepared, statusMessage = "Undone")
                        } else {
                            sessionState.update { it.copy(statusMessage = "Nothing to undo") }
                        }
                    }
                    .onFailure { err ->
                        sessionState.update { it.copy(statusMessage = err.message ?: "Undo failed") }
                    }
            } finally {
                inFlightAction = false
            }
        }
    }

    fun bury() {
        val card = sessionState.value.card ?: return
        if (inFlightAction) return
        inFlightAction = true
        viewModelScope.launch {
            try {
                repository.buryCard(card.cardId)
                val next = repository.getNextCard(deckId)
                val prepared = next?.let { prepareCard(it) }
                applyPreparedCard(prepared, statusMessage = "Buried")
            } finally {
                inFlightAction = false
            }
        }
    }

    fun onGestureInput(input: GestureInput, onReplayAudio: () -> Unit) {
        val settings = uiState.value.settings
        val action = gestureDispatcher.resolveAction(
            input = input,
            isBack = sessionState.value.isBackVisible,
            mapping = settings.gestureMapping,
            hideHardAndEasy = settings.hideHardAndEasy,
        )
        if (action == GestureAction.NONE) return
        sessionState.update {
            it.copy(
                lastGestureAction = action,
                lastGestureActionSeq = it.lastGestureActionSeq + 1,
            )
        }
        executeAction(action, onReplayAudio)
    }

    private fun executeAction(action: GestureAction, onReplayAudio: () -> Unit) {
        when (action) {
            GestureAction.SHOW_ANSWER -> showAnswer()
            GestureAction.AGAIN -> answer(1)
            GestureAction.HARD -> answer(2)
            GestureAction.GOOD -> answer(3)
            GestureAction.EASY -> answer(4)
            GestureAction.UNDO -> undo()
            GestureAction.REPLAY_AUDIO -> onReplayAudio()
            GestureAction.BURY -> bury()
            GestureAction.NONE -> Unit
        }
    }

    private suspend fun prepareCard(card: StudyCardPayload): PreparedCard =
        withContext(parseDispatcher) {
            val front = CardContentParser.parse(card.frontHtml)
            val backOnlyHtml = CardContentParser.extractBackBody(card.backHtml, hideFront = true)
            val back = CardContentParser.parse(backOnlyHtml)
            val imageNames = buildSet {
                addAll(front.imageFiles)
                addAll(back.imageFiles)
            }
            val images = if (imageNames.isEmpty()) {
                emptyMap()
            } else {
                buildMap(imageNames.size) {
                    for (name in imageNames) {
                        repository.resolveMediaFile(name)?.let { put(name, it) }
                    }
                }
            }
            PreparedCard(
                card = card,
                parsedFront = front,
                parsedBack = back,
                resolvedImages = images,
            )
        }

    private fun applyPreparedCard(prepared: PreparedCard?, statusMessage: String?) {
        if (prepared != null) {
            cardShownAtMs = System.currentTimeMillis()
            sessionState.update { current ->
                current.copy(
                    card = prepared.card,
                    parsedFront = prepared.parsedFront,
                    parsedBack = prepared.parsedBack,
                    resolvedImages = prepared.resolvedImages,
                    isBackVisible = false,
                    isLoading = false,
                    statusMessage = statusMessage,
                    autoPlayTriggerSeq = current.autoPlayTriggerSeq + 1,
                )
            }
        } else {
            sessionState.update { current ->
                current.copy(
                    card = null,
                    parsedFront = null,
                    parsedBack = null,
                    resolvedImages = emptyMap(),
                    isBackVisible = false,
                    isLoading = false,
                    statusMessage = statusMessage,
                )
            }
        }
    }

    class Factory(
        private val deckId: Long,
        private val repository: AnkiRepository,
        private val settingsStore: AppSettingsStore,
        private val gestureDispatcher: GestureDispatcher,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            StudyViewModel(deckId, repository, settingsStore, gestureDispatcher) as T
    }
}
