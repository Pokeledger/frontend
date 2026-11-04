package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityError
import ca.cstjean.pokeledger.domain.inventory.RemoveResult
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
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
class InventoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeInventoryRepository()
    private val holo = Possession("p1", card(), Finish.HOLO, 2)
    private val normal = Possession("p2", card(), Finish.NORMAL, 3)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun page(vararg items: Possession, page: Int = 1, total: Int = items.size) =
        InventoryResult.Success(PagedResult(items.toList(), page, total))

    private fun TestScope.loaded(result: InventoryResult = page(holo, normal)): InventoryViewModel {
        repository.listResult = result
        return InventoryViewModel(repository).also {
            it.refresh()
            advanceUntilIdle()
        }
    }

    @Test
    fun beforeTheFirstAnswer_itIsLoading() = runTest(dispatcher) {
        repository.holdList()
        val viewModel = InventoryViewModel(repository)

        assertTrue(viewModel.state.value.isLoading)
        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoading)

        repository.answerList(page(holo))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf(holo), viewModel.state.value.items)
    }

    @Test
    fun anEmptyInventory_isNotAnError() = runTest(dispatcher) {
        val viewModel = loaded(page())

        val state = viewModel.state.value
        assertTrue(state.items.isEmpty())
        assertFalse(state.isLoading)
        assertNull(state.failure)
    }

    @Test
    fun aFailure_isDistinctFromEmptyAndCanBeRetried() = runTest(dispatcher) {
        val viewModel = loaded(InventoryResult.Failed(RequestFailure.NETWORK))

        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isLoading)

        repository.listResult = page(holo)
        viewModel.refresh()
        advanceUntilIdle()

        assertNull(viewModel.state.value.failure)
        assertEquals(listOf(holo), viewModel.state.value.items)
    }

    @Test
    fun refreshing_keepsTheListUntilTheNewPageArrives() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdList()

        viewModel.refresh()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertEquals(2, viewModel.state.value.items.size)

        repository.answerList(page(holo, normal, Possession("p3", card("b"), Finish.REVERSE, 1)))
        advanceUntilIdle()
        assertEquals(3, viewModel.state.value.items.size)
    }

    @Test
    fun loadMore_appendsTheNextPage() = runTest(dispatcher) {
        val viewModel = loaded(page(holo, total = 11))
        assertTrue(viewModel.state.value.hasMore)

        repository.listResult = page(normal, page = 2, total = 11)
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(holo, normal), viewModel.state.value.items)
        assertEquals(listOf(1, 2), repository.listCalls)
        assertFalse(viewModel.state.value.hasMore)

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(2, repository.listCalls.size)
    }

    @Test
    fun loadMore_failureKeepsTheItems() = runTest(dispatcher) {
        val viewModel = loaded(page(holo, total = 11))
        repository.listResult = InventoryResult.Failed(RequestFailure.SERVER)

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(holo), viewModel.state.value.items)
        assertEquals(RequestFailure.SERVER, viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isLoadingMore)
    }

    @Test
    fun editing_opensAndClosesTheFinishDialog() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.startEditing(holo)
        assertEquals(holo, viewModel.state.value.editing)
        assertEquals("2", viewModel.state.value.quantity)
        assertEquals(Finish.HOLO, viewModel.state.value.selectedFinish)
        viewModel.stopEditing()

        assertNull(viewModel.state.value.editing)
    }

    @Test
    fun aFinishChange_refreshesTheListAndClosesTheDialog() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing(holo)
        repository.changeResult = ChangeFinishResult.Success(normal.copy(quantity = 5))
        repository.listResult = page(normal.copy(quantity = 5))

        viewModel.selectFinish(Finish.NORMAL)
        viewModel.saveEdits()
        advanceUntilIdle()

        assertEquals(listOf("p1" to Finish.NORMAL), repository.changes)
        assertNull(viewModel.state.value.editing)
        assertEquals(listOf(normal.copy(quantity = 5)), viewModel.state.value.items)
        assertFalse(viewModel.state.value.isChangingFinish)
    }

    @Test
    fun choosingAFinish_doesNotSaveBeforeConfirmation() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing(holo)

        viewModel.selectFinish(Finish.HOLO)
        viewModel.stopEditing()
        viewModel.saveEdits()
        advanceUntilIdle()

        assertTrue(repository.changes.isEmpty())
    }

    @Test
    fun repeatedChoices_sendOneRequestAndKeepTheDialogOpen() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing(holo)
        repository.holdChange()

        viewModel.selectFinish(Finish.NORMAL)
        viewModel.saveEdits()
        viewModel.selectFinish(Finish.REVERSE)
        viewModel.saveEdits()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isChangingFinish)
        viewModel.stopEditing()
        viewModel.startEditing(normal)
        assertEquals(holo, viewModel.state.value.editing)

        repository.answerChange(ChangeFinishResult.Success(normal))
        advanceUntilIdle()

        assertEquals(1, repository.changes.size)
    }

    @Test
    fun refusals_keepTheDialogOpenWithTheirMessage() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing(holo)

        fun refuse(result: ChangeFinishResult): FinishError? {
            repository.changeResult = result
            viewModel.selectFinish(Finish.NORMAL)
            viewModel.saveEdits()
            advanceUntilIdle()
            return viewModel.state.value.finishError
        }

        assertEquals(FinishError.NotAvailable, refuse(ChangeFinishResult.FinishNotAvailable))
        assertEquals(FinishError.Overflow, refuse(ChangeFinishResult.QuantityOverflow))
        assertEquals(
            FinishError.Request(RequestFailure.NETWORK),
            refuse(ChangeFinishResult.Failed(RequestFailure.NETWORK))
        )
        assertEquals(holo, viewModel.state.value.editing)

        val callsBefore = repository.listCalls.size
        assertEquals(FinishError.NotFound, refuse(ChangeFinishResult.NotFound))
        // The possession is gone: the list is read again.
        assertEquals(callsBefore + 1, repository.listCalls.size)
    }

    @Test
    fun editingQuantity_replacesTheTotalAndKeepsTheAnswerWhenRefreshFails() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing(holo)
        viewModel.changeQuantity("12000")
        repository.changeResult = ChangeFinishResult.Success(holo.copy(quantity = 12000))
        repository.listResult = InventoryResult.Failed(RequestFailure.NETWORK)

        viewModel.saveEdits()
        advanceUntilIdle()

        assertEquals(listOf(Triple("p1", Finish.HOLO, 12000)), repository.updates)
        assertEquals(12000, viewModel.state.value.items.first { it.id == "p1" }.quantity)
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertNull(viewModel.state.value.editing)
    }

    @Test
    fun invalidQuantitiesAndFinishes_neverReachTheRepository() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing(holo)
        listOf("", "0", "-1", "1.5", "2147483648").forEach {
            viewModel.changeQuantity(it)
            viewModel.saveEdits()
            assertTrue(viewModel.state.value.quantityError != null)
        }
        val onlyHolo = holo.copy(card = card(finishes = listOf(Finish.HOLO)))
        viewModel.startEditing(onlyHolo)
        viewModel.selectFinish(Finish.NORMAL)
        viewModel.saveEdits()
        advanceUntilIdle()

        assertEquals(FinishError.NotAvailable, viewModel.state.value.finishError)
        assertTrue(repository.updates.isEmpty())
    }

    @Test
    fun aServerQuantityRefusal_keepsTheDraftAndOriginalPossessions() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startEditing(holo)
        viewModel.changeQuantity("9")
        repository.changeResult = ChangeFinishResult.InvalidQuantity(QuantityError.TOO_LARGE)
        viewModel.saveEdits()
        advanceUntilIdle()

        assertEquals("9", viewModel.state.value.quantity)
        assertEquals(QuantityError.TOO_LARGE, viewModel.state.value.quantityError)
        assertEquals(listOf(holo, normal), viewModel.state.value.items)
        assertEquals(holo, viewModel.state.value.editing)
    }

    @Test
    fun cancellingRemoval_preservesThePossessionWithoutARequest() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startRemoving(holo)
        assertEquals(holo, viewModel.state.value.removing)
        viewModel.stopRemoving()
        viewModel.confirmRemoval()
        advanceUntilIdle()

        assertNull(viewModel.state.value.removing)
        assertTrue(repository.removals.isEmpty())
        assertEquals(listOf(holo, normal), viewModel.state.value.items)
    }

    @Test
    fun confirmedRemoval_isSingleFlightAndSurvivesARefreshFailure() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdRemove()
        repository.listResult = InventoryResult.Failed(RequestFailure.NETWORK)
        viewModel.startRemoving(holo)
        viewModel.confirmRemoval()
        viewModel.confirmRemoval()
        advanceUntilIdle()
        viewModel.stopRemoving()
        viewModel.startEditing(normal)
        viewModel.startRemoving(normal)
        viewModel.refresh()
        viewModel.loadMore()

        assertTrue(viewModel.state.value.isRemoving)
        assertEquals(holo, viewModel.state.value.removing)
        repository.answerRemove(RemoveResult.Success)
        advanceUntilIdle()

        assertEquals(listOf("p1"), repository.removals)
        assertEquals(listOf(normal), viewModel.state.value.items)
        assertNull(viewModel.state.value.removing)
        assertFalse(viewModel.state.value.isRemoving)
    }

    @Test
    fun aFailedRemoval_keepsThePossessionAndCanBeRetried() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.removeResult = RemoveResult.Failed(RequestFailure.SERVER)
        viewModel.startRemoving(holo)
        viewModel.confirmRemoval()
        advanceUntilIdle()

        assertEquals(listOf(holo, normal), viewModel.state.value.items)
        assertEquals(FinishError.Request(RequestFailure.SERVER), viewModel.state.value.removeError)
        assertEquals(holo, viewModel.state.value.removing)
        repository.removeResult = RemoveResult.Success
        repository.listResult = page(normal)
        viewModel.confirmRemoval()
        advanceUntilIdle()
        assertEquals(listOf(normal), viewModel.state.value.items)
    }

    @Test
    fun anAbsentPossession_isRemovedFromTheListEvenIfRefreshFails() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.listResult = InventoryResult.Failed(RequestFailure.NETWORK)
        repository.changeResult = ChangeFinishResult.NotFound
        viewModel.startEditing(holo)
        viewModel.saveEdits()
        advanceUntilIdle()
        assertEquals(listOf(normal), viewModel.state.value.items)
        assertEquals(FinishError.NotFound, viewModel.state.value.finishError)
        viewModel.saveEdits()
        assertEquals(1, repository.updates.size)

        viewModel.stopEditing()
        viewModel.startRemoving(normal)
        repository.removeResult = RemoveResult.NotFound
        viewModel.confirmRemoval()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.items.isEmpty())
        assertEquals(FinishError.NotFound, viewModel.state.value.removeError)
        viewModel.confirmRemoval()
        assertEquals(1, repository.removals.size)
    }

    @Test
    fun anOlderPage_cannotRestoreARemovedPossession() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdList()
        viewModel.refresh()
        advanceUntilIdle()
        viewModel.startRemoving(holo)
        repository.listResult = page(normal)
        viewModel.confirmRemoval()
        advanceUntilIdle()
        repository.answerList(page(holo, normal))
        advanceUntilIdle()

        assertEquals(listOf(normal), viewModel.state.value.items)
    }
}
