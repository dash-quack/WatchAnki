package com.watchanki.wear.ui.study

import com.watchanki.shared.model.DeckSummary
import com.watchanki.shared.model.StudyCardPayload
import com.watchanki.wear.data.AnkiRepository
import com.watchanki.wear.data.FullSyncDirection
import com.watchanki.wear.data.SyncState
import com.watchanki.wear.data.SyncSummary
import com.watchanki.wear.data.prefs.AppSettings
import com.watchanki.wear.gesture.GestureAction
import com.watchanki.wear.gesture.GestureDispatcher
import com.watchanki.wear.gesture.GestureInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class StudyViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun card(id: Long, deckId: Long = 10L, front: String = "日本語[にほんご]", back: String = "Japanese"): StudyCardPayload =
        StudyCardPayload(
            cardId = id,
            noteId = id,
            cardOrd = 0,
            deckId = deckId,
            frontHtml = front,
            backHtml = "$front<hr id=answer>$back",
        )

    private class FakeRepository(
        cards: List<StudyCardPayload>,
        initialDecks: List<DeckSummary>,
    ) : AnkiRepository {
        val queue = ArrayDeque(cards)
        val answeredEases = mutableListOf<Int>()
        val decksFlow = MutableStateFlow(initialDecks)
        val mediaFile = File("fake_diagram.png")
        var undoResult: StudyCardPayload? = null

        override val decks: Flow<List<DeckSummary>> = decksFlow
        override val syncState: Flow<SyncState> = MutableStateFlow(SyncState.Idle)
        override val mediaSyncStatus: Flow<String?> = MutableStateFlow(null)

        override suspend fun refreshDecks(): Result<List<DeckSummary>> = Result.success(decksFlow.value)
        override suspend fun getNextCard(deckId: Long): StudyCardPayload? = queue.firstOrNull()
        override suspend fun answerCard(card: StudyCardPayload, ease: Int, timeTakenMs: Long): Result<Unit> {
            answeredEases += ease
            queue.removeFirstOrNull()
            return Result.success(Unit)
        }
        override suspend fun undoLastReview(): Result<StudyCardPayload?> = Result.success(undoResult)
        override suspend fun buryCard(cardId: Long): Result<Unit> {
            queue.removeAll { it.cardId == cardId }
            return Result.success(Unit)
        }
        override suspend fun syncNow(): Result<SyncSummary> = Result.success(SyncSummary(1, 2))
        override suspend fun fullSync(direction: FullSyncDirection): Result<SyncSummary> = Result.success(SyncSummary(1, 2))
        override fun resolveMediaFile(filename: String): File? = if (filename == "diagram.png") mediaFile else null
    }

    @Test
    fun loadsCardParsesContentAndResolvesImagesWithoutMainThreadWork() = runTest(testDispatcher) {
        val repo = FakeRepository(
            cards = listOf(card(1L, front = "<img src=\"diagram.png\">漢字[かんじ]")),
            initialDecks = listOf(DeckSummary(id = 10L, name = "JP", shortName = "JP", newCount = 1)),
        )
        val settings = MutableStateFlow(AppSettings())
        val vm = StudyViewModel(
            deckId = 10L,
            repository = repo,
            settingsFlow = settings,
            gestureDispatcher = GestureDispatcher(),
            parseDispatcher = testDispatcher,
        )

        val collector = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(1L, state.card?.cardId)
        assertNotNull(state.parsedFront)
        assertNotNull(state.parsedBack)
        assertEquals(repo.mediaFile, state.resolvedImages["diagram.png"])
        collector.cancel()
    }

    @Test
    fun answeringCardDoesNotFlashLoadingSpinner() = runTest(testDispatcher) {
        val repo = FakeRepository(
            cards = listOf(card(1L), card(2L)),
            initialDecks = listOf(DeckSummary(id = 10L, name = "JP", shortName = "JP", newCount = 2)),
        )
        val settings = MutableStateFlow(AppSettings())
        val vm = StudyViewModel(
            deckId = 10L,
            repository = repo,
            settingsFlow = settings,
            gestureDispatcher = GestureDispatcher(),
            parseDispatcher = testDispatcher,
        )

        val loadingAfterFirstCard = mutableListOf<Boolean>()
        var sawFirstCard = false
        val collector = launch {
            vm.uiState.collect { st ->
                if (st.card?.cardId == 1L) sawFirstCard = true
                if (sawFirstCard) loadingAfterFirstCard += st.isLoading
            }
        }
        advanceUntilIdle()

        vm.showAnswer()
        advanceUntilIdle()
        vm.answer(3)
        advanceUntilIdle()

        assertEquals(2L, vm.uiState.value.card?.cardId)
        assertTrue("Expected no isLoading=true flash between cards, got $loadingAfterFirstCard", loadingAfterFirstCard.none { it })
        collector.cancel()
    }

    @Test
    fun unrelatedDeckAndReviewedTodayChangesDoNotEmitSpuriousStates() = runTest(testDispatcher) {
        val repo = FakeRepository(
            cards = listOf(card(1L)),
            initialDecks = listOf(
                DeckSummary(id = 10L, name = "JP", shortName = "JP", newCount = 1),
                DeckSummary(id = 99L, name = "Other", shortName = "Other", newCount = 5),
            ),
        )
        val settings = MutableStateFlow(AppSettings(reviewedToday = 0))
        val vm = StudyViewModel(
            deckId = 10L,
            repository = repo,
            settingsFlow = settings,
            gestureDispatcher = GestureDispatcher(),
            parseDispatcher = testDispatcher,
        )

        val emissions = mutableListOf<StudyUiState>()
        val collector = launch { vm.uiState.collect { emissions += it } }
        advanceUntilIdle()
        val countBefore = emissions.size

        // Unrelated deck count changes & reviewedToday increments should NOT emit.
        repo.decksFlow.value = listOf(
            DeckSummary(id = 10L, name = "JP", shortName = "JP", newCount = 1),
            DeckSummary(id = 99L, name = "Other", shortName = "Other", newCount = 4),
        )
        settings.value = settings.value.copy(reviewedToday = 1, lastSyncedAtMs = 12345L)
        advanceUntilIdle()

        assertEquals("Expected zero spurious emissions", countBefore, emissions.size)
        collector.cancel()
    }

    @Test
    fun statusMessageAndGestureActionEmitAndHideHardEasyClampsRating() = runTest(testDispatcher) {
        val repo = FakeRepository(
            cards = listOf(card(1L), card(2L)),
            initialDecks = listOf(DeckSummary(id = 10L, name = "JP", shortName = "JP", newCount = 2)),
        )
        val settings = MutableStateFlow(AppSettings(hideHardAndEasy = true))
        val vm = StudyViewModel(
            deckId = 10L,
            repository = repo,
            settingsFlow = settings,
            gestureDispatcher = GestureDispatcher(),
            parseDispatcher = testDispatcher,
        )

        val collector = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        // Undo when nothing to undo must update statusMessage in uiState.
        vm.undo()
        advanceUntilIdle()
        assertEquals("Nothing to undo", vm.uiState.value.statusMessage)

        // Single pinch on front emits SHOW_ANSWER.
        vm.onGestureInput(GestureInput.SINGLE_PINCH) {}
        advanceUntilIdle()
        assertEquals(GestureAction.SHOW_ANSWER, vm.uiState.value.lastGestureAction)
        assertTrue(vm.uiState.value.isBackVisible)

        // Hard (2) clamped to Good (3) when hideHardAndEasy=true.
        vm.answer(2)
        advanceUntilIdle()
        assertEquals(listOf(3), repo.answeredEases)
        assertEquals(2L, vm.uiState.value.card?.cardId)
        collector.cancel()
    }
}
