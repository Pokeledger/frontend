package ca.cstjean.pokeledger.ui.binders

import ca.cstjean.pokeledger.domain.binders.BinderEntry
import ca.cstjean.pokeledger.domain.binders.BinderResult
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.binders.LineageCoverage
import ca.cstjean.pokeledger.domain.binders.RemoveFromBinderResult
import ca.cstjean.pokeledger.domain.binders.ReorderResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BinderDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeBinderRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun ids(entries: List<BinderEntry>) = entries.map { it.id }

    @Test
    fun aLateSaveCannotReplaceAnotherBinder() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdReorder()
        viewModel.startEditing()
        viewModel.move(0, 2)
        viewModel.saveOrder()
        advanceUntilIdle()
        val other = binder(id = "b2", name = "Autre", entries = listOf(entry("other")))
        repository.getResult = BinderResult.Success(other)
        viewModel.open("b2")
        advanceUntilIdle()
        repository.answerReorder(ReorderResult.Saved(binder()))
        advanceUntilIdle()
        assertEquals("b2", viewModel.state.value.binderId)
        assertEquals("Autre", viewModel.state.value.name)
        assertEquals(other.entries, viewModel.state.value.entries)
        assertNull(viewModel.state.value.notice)
    }

    @Test
    fun aLateRemovalCannotReloadAnotherBinder() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdRemove()
        viewModel.askRemove(viewModel.state.value.entries.first())
        viewModel.confirmRemove()
        advanceUntilIdle()
        repository.getResult = BinderResult.Success(binder(id = "b2"))
        viewModel.open("b2")
        advanceUntilIdle()
        val reads = repository.getCalls.size
        repository.answerRemove(RemoveFromBinderResult.Removed)
        advanceUntilIdle()
        assertEquals(reads, repository.getCalls.size)
        assertNull(viewModel.state.value.notice)
    }

    private fun TestScope.loaded(): BinderDetailViewModel = BinderDetailViewModel(repository).also {
        it.open("b1")
        advanceUntilIdle()
    }

    @Test
    fun beforeTheAnswer_itIsLoading_thenTheCardsAppearInTheSavedOrder() = runTest(dispatcher) {
        repository.holdGet()
        val viewModel = BinderDetailViewModel(repository)

        assertTrue(viewModel.state.value.isLoading)
        viewModel.open("b1")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoading)
        repository.answerGet(BinderResult.Success(binder()))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals("Famille Évoli", state.name)
        assertEquals(listOf("e1", "e2", "e3"), ids(state.entries))
        assertEquals(BinderSort.CUSTOM, state.sort)
        assertEquals(listOf("b1" to BinderSort.CUSTOM), repository.getCalls)
    }

    @Test
    fun anEmptyBinder_isNotAnError() = runTest(dispatcher) {
        repository.getResult = BinderResult.Success(binder(entries = emptyList()))
        val viewModel = loaded()

        assertTrue(viewModel.state.value.entries.isEmpty())
        assertNull(viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun aFailure_isKept_andRetryReadsAgain() = runTest(dispatcher) {
        repository.getResult = BinderResult.Failed(RequestFailure.NETWORK)
        val viewModel = loaded()
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)

        repository.getResult = BinderResult.Success(binder())
        viewModel.retry()
        advanceUntilIdle()

        assertNull(viewModel.state.value.failure)
        assertEquals(3, viewModel.state.value.entries.size)
    }

    @Test
    fun aBinderDeletedElsewhere_isReportedAsNotFound() = runTest(dispatcher) {
        repository.getResult = BinderResult.NotFound

        val viewModel = loaded()

        assertTrue(viewModel.state.value.notFound)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun openingAnotherBinder_startsFromBlank_andRetryWithoutOneDoesNothing() = runTest(dispatcher) {
        val viewModel = BinderDetailViewModel(repository)
        viewModel.retry()
        advanceUntilIdle()
        assertTrue(repository.getCalls.isEmpty())

        viewModel.open("b1")
        advanceUntilIdle()
        viewModel.selectSort(BinderSort.NUMBER)
        advanceUntilIdle()
        viewModel.open("b2")
        advanceUntilIdle()

        assertEquals("b2", viewModel.state.value.binderId)
        assertEquals(BinderSort.CUSTOM, viewModel.state.value.sort)
        assertEquals("b2" to BinderSort.CUSTOM, repository.getCalls.last())
    }

    @Test
    fun showingTheBinderAgain_readsItAgain_withTheSortChosen() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.selectSort(BinderSort.LINEAGE)
        advanceUntilIdle()
        val calls = repository.getCalls.size

        viewModel.open("b1")
        advanceUntilIdle()

        assertEquals(calls + 1, repository.getCalls.size)
        assertEquals("b1" to BinderSort.LINEAGE, repository.getCalls.last())
    }

    @Test
    fun aTemporarySort_isAskedFromTheServer_andGoingBackGivesTheSavedOrder() = runTest(dispatcher) {
        val viewModel = loaded()
        val saved = viewModel.state.value.entries
        repository.getResult = BinderResult.Success(
            binder(
                sort = BinderSort.LINEAGE,
                entries = saved.reversed()
            ).copy(coverage = LineageCoverage(2, 3))
        )

        viewModel.selectSort(BinderSort.LINEAGE)
        advanceUntilIdle()

        assertEquals(BinderSort.LINEAGE, viewModel.state.value.sort)
        assertEquals(listOf("e3", "e2", "e1"), ids(viewModel.state.value.entries))
        assertEquals(LineageCoverage(2, 3), viewModel.state.value.coverage)
        // « Mon ordre » again: the server gives the saved order back; nothing was saved by the sort.
        repository.getResult = BinderResult.Success(binder())
        viewModel.selectSort(BinderSort.CUSTOM)
        advanceUntilIdle()

        assertEquals(listOf("e1", "e2", "e3"), ids(viewModel.state.value.entries))
        assertNull(viewModel.state.value.coverage)
        assertTrue(repository.reordered.isEmpty())
        assertEquals(
            listOf(BinderSort.CUSTOM, BinderSort.LINEAGE, BinderSort.CUSTOM),
            repository.getCalls.map { it.second }
        )
    }

    @Test
    fun choosingTheSortAlreadyShown_doesNothing() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.selectSort(BinderSort.CUSTOM)
        advanceUntilIdle()

        assertEquals(1, repository.getCalls.size)
    }

    @Test
    fun theSortCannotChange_whileThePlacementIsOpen() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing()

        viewModel.selectSort(BinderSort.NUMBER)
        advanceUntilIdle()

        assertEquals(BinderSort.CUSTOM, viewModel.state.value.sort)
        assertEquals(1, repository.getCalls.size)
    }

    @Test
    fun theTemporarySorts_cannotBeEdited() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.selectSort(BinderSort.NUMBER)
        advanceUntilIdle()

        viewModel.startEditing()

        assertFalse(viewModel.state.value.isEditing)
    }

    @Test
    fun aBinderOfOneCard_hasNothingToPlace() = runTest(dispatcher) {
        repository.getResult = BinderResult.Success(binder(entries = listOf(entry())))
        val viewModel = loaded()

        viewModel.startEditing()

        assertFalse(viewModel.state.value.isEditing)
    }

    @Test
    fun movingCards_changesOnlyTheDraft_untilTheOrderIsSaved() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.startEditing()
        assertTrue(viewModel.state.value.isEditing)
        assertFalse(viewModel.state.value.hasChanges)
        viewModel.move(2, 0)

        val state = viewModel.state.value
        assertEquals(listOf("e3", "e1", "e2"), ids(state.shown))
        assertEquals(listOf("e1", "e2", "e3"), ids(state.entries))
        assertTrue(state.hasChanges)
        assertTrue(repository.reordered.isEmpty())
    }

    @Test
    fun savingTheOrder_isConfirmedByTheServer_beforeItIsAnnounced() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing()
        viewModel.move(2, 0)
        repository.holdReorder()

        viewModel.saveOrder()
        advanceUntilIdle()

        // Not announced, and still editing, until the server answered.
        assertTrue(viewModel.state.value.isSaving)
        assertTrue(viewModel.state.value.isEditing)
        assertNull(viewModel.state.value.notice)
        viewModel.saveOrder()
        viewModel.move(0, 1)
        viewModel.cancelEditing()
        assertEquals(listOf("b1" to listOf("e3", "e1", "e2")), repository.reordered)
        assertEquals(listOf("e3", "e1", "e2"), ids(viewModel.state.value.shown))
        assertFalse(viewModel.state.value.askDiscard)

        repository.answerReorder(
            ReorderResult.Saved(binder(entries = listOf(entry("e3"), entry("e1"), entry("e2"))))
        )
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isEditing)
        assertFalse(state.isSaving)
        assertEquals(BinderNotice.ORDER_SAVED, state.notice)
        assertEquals(listOf("e3", "e1", "e2"), ids(state.entries))
    }

    @Test
    fun aFailureToSave_keepsThePlacementTheUserMade_andTryingAgainWorks() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing()
        viewModel.move(0, 2)
        repository.reorderResult = ReorderResult.Failed(RequestFailure.NETWORK)

        viewModel.saveOrder()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isEditing)
        assertFalse(state.isSaving)
        assertEquals(OrderError.Request(RequestFailure.NETWORK), state.orderError)
        assertEquals(listOf("e2", "e3", "e1"), ids(state.shown))
        assertNull(state.notice)

        repository.reorderResult = null
        viewModel.saveOrder()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isEditing)
        assertNull(viewModel.state.value.orderError)
        assertEquals(BinderNotice.ORDER_SAVED, viewModel.state.value.notice)
    }

    @Test
    fun savingWithoutAChange_justClosesThePlacement() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing()

        viewModel.saveOrder()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isEditing)
        assertTrue(repository.reordered.isEmpty())
    }

    @Test
    fun aBinderChangedElsewhere_isReadAgain_andTheUserIsTold() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing()
        viewModel.move(0, 1)
        repository.reorderResult = ReorderResult.OutOfDate
        val calls = repository.getCalls.size

        viewModel.saveOrder()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isEditing)
        assertEquals(OrderError.OutOfDate, state.orderError)
        assertEquals(calls + 1, repository.getCalls.size)
    }

    @Test
    fun aBinderDeletedWhilePlacing_isReportedAsNotFound() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing()
        viewModel.move(0, 1)
        repository.reorderResult = ReorderResult.NotFound

        viewModel.saveOrder()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.notFound)
        assertFalse(viewModel.state.value.isEditing)
    }

    @Test
    fun cancellingWithoutAChange_closesAtOnce_andWithOneAsksFirst() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing()
        viewModel.cancelEditing()
        assertFalse(viewModel.state.value.isEditing)
        assertFalse(viewModel.state.value.askDiscard)

        viewModel.startEditing()
        viewModel.move(0, 2)
        viewModel.cancelEditing()

        assertTrue(viewModel.state.value.askDiscard)
        assertTrue(viewModel.state.value.isEditing)
        viewModel.keepEditing()
        assertFalse(viewModel.state.value.askDiscard)
        assertEquals(listOf("e2", "e3", "e1"), ids(viewModel.state.value.shown))

        viewModel.cancelEditing()
        viewModel.discardChanges()

        assertFalse(viewModel.state.value.isEditing)
        assertEquals(listOf("e1", "e2", "e3"), ids(viewModel.state.value.shown))
        assertTrue(repository.reordered.isEmpty())
    }

    @Test
    fun theBinderIsNotReadAgain_whileThePlacementIsOpen() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing()
        viewModel.move(0, 2)
        val calls = repository.getCalls.size

        viewModel.open("b1")
        advanceUntilIdle()

        assertEquals(calls, repository.getCalls.size)
        assertEquals(listOf("e2", "e3", "e1"), ids(viewModel.state.value.shown))
    }

    @Test
    fun removing_asksFirst_andTheInventoryIsNotInvolved() = runTest(dispatcher) {
        val viewModel = loaded()
        val first = viewModel.state.value.entries.first()

        viewModel.askRemove(first)
        assertEquals(first, viewModel.state.value.pendingRemove)
        assertTrue(repository.removed.isEmpty())
        viewModel.cancelRemove()

        assertNull(viewModel.state.value.pendingRemove)
        assertTrue(repository.removed.isEmpty())
    }

    @Test
    fun confirmingARemoval_announcesItOnlyOnceTheServerAnswered_thenReadsTheBinder() =
        runTest(dispatcher) {
            val viewModel = loaded()
            val first = viewModel.state.value.entries.first()
            repository.holdRemove()
            viewModel.askRemove(first)

            viewModel.confirmRemove()
            advanceUntilIdle()
            assertTrue(viewModel.state.value.isRemoving)
            assertNull(viewModel.state.value.notice)
            viewModel.confirmRemove()
            viewModel.cancelRemove()
            viewModel.askRemove(viewModel.state.value.entries.last())
            assertEquals(listOf("b1" to first.possession.id), repository.removed)
            assertEquals(first, viewModel.state.value.pendingRemove)

            repository.getResult =
                BinderResult.Success(binder(entries = listOf(entry("e2"), entry("e3"))))
            repository.answerRemove(RemoveFromBinderResult.Removed)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertNull(state.pendingRemove)
            assertEquals(BinderNotice.REMOVED, state.notice)
            assertEquals(listOf("e2", "e3"), ids(state.entries))
        }

    @Test
    fun aFailedRemoval_keepsTheDialogAndTheCard_andAnotherTryWorks() = runTest(dispatcher) {
        val viewModel = loaded()
        val first = viewModel.state.value.entries.first()
        repository.removeResult = RemoveFromBinderResult.Failed(RequestFailure.SERVER)
        viewModel.askRemove(first)

        viewModel.confirmRemove()
        advanceUntilIdle()

        assertEquals(first, viewModel.state.value.pendingRemove)
        assertEquals(RequestFailure.SERVER, viewModel.state.value.removeFailure)
        assertEquals(3, viewModel.state.value.entries.size)

        repository.removeResult = RemoveFromBinderResult.NotFound
        viewModel.confirmRemove()
        advanceUntilIdle()
        assertNull(viewModel.state.value.pendingRemove)
        assertEquals(BinderNotice.REMOVED, viewModel.state.value.notice)
    }

    @Test
    fun aConflictingRemoval_saysTheBinderChanged_neverThatTheCardWasRemoved() =
        runTest(dispatcher) {
            val viewModel = loaded()
            repository.removeResult = RemoveFromBinderResult.Conflict
            viewModel.askRemove(viewModel.state.value.entries.first())

            viewModel.confirmRemove()
            advanceUntilIdle()

            assertNull(viewModel.state.value.pendingRemove)
            assertEquals(BinderNotice.CONFLICT, viewModel.state.value.notice)
            assertEquals(3, viewModel.state.value.entries.size)
        }

    @Test
    fun theNotice_canBeDismissed() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.askRemove(viewModel.state.value.entries.first())
        viewModel.confirmRemove()
        advanceUntilIdle()

        viewModel.dismissNotice()

        assertNull(viewModel.state.value.notice)
    }

    @Test
    fun actionsWithNoBinderOpen_doNothing() = runTest(dispatcher) {
        val viewModel = BinderDetailViewModel(repository)

        viewModel.startEditing()
        viewModel.saveOrder()
        viewModel.confirmRemove()
        viewModel.discardChanges()
        advanceUntilIdle()

        assertTrue(repository.reordered.isEmpty())
        assertTrue(repository.removed.isEmpty())
    }

    @Test
    fun aFailedSortRead_keepsTheSortShown() = runTest(dispatcher) {
        val viewModel = loaded()
        val entries = viewModel.state.value.entries
        repository.getResult = BinderResult.Failed(RequestFailure.NETWORK)

        viewModel.selectSort(BinderSort.NUMBER)
        advanceUntilIdle()

        assertEquals(BinderSort.CUSTOM, viewModel.state.value.sort)
        assertEquals(entries, viewModel.state.value.entries)
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
    }

    @Test
    fun whilePlacing_noCardCanBeRemoved() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing()

        viewModel.askRemove(viewModel.state.value.entries.first())

        assertNull(viewModel.state.value.pendingRemove)
    }

    @Test
    fun theLastSortTapped_wins_andIsShownAtOnce() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdGet()

        viewModel.selectSort(BinderSort.NUMBER)
        assertEquals(BinderSort.NUMBER, viewModel.state.value.shownSort)
        viewModel.selectSort(BinderSort.CUSTOM)
        assertEquals(BinderSort.CUSTOM, viewModel.state.value.shownSort)
        repository.answerGet(BinderResult.Success(binder()))
        advanceUntilIdle()

        assertEquals(BinderSort.CUSTOM, viewModel.state.value.sort)
        assertNull(viewModel.state.value.pendingSort)
    }
}
