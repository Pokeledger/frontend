package ca.cstjean.pokeledger.ui.card

import ca.cstjean.pokeledger.domain.catalog.CardResult
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.RemoveItemResult
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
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
class CardDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val inventory = FakeInventoryRepository()
    private val catalog = FakeCatalogRepository()
    private val holo = Possession("p1", card(), Finish.HOLO, 1)
    private val normal = Possession("p2", card(), Finish.NORMAL, 1)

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

    private fun TestScope.opened(result: InventoryResult = page(holo, normal)) =
        CardDetailViewModel(catalog, inventory).also {
            inventory.listResult = result
            it.open("eevee", null)
            advanceUntilIdle()
        }

    @Test
    fun anOwnedCard_isReadFromItsPossessions_inEveryFinish() = runTest(dispatcher) {
        val viewModel = opened()

        val state = viewModel.state.value
        assertEquals("Eevee", state.card?.name)
        assertEquals(2, state.owned?.total)
        assertEquals(
            listOf(Finish.NORMAL, Finish.HOLO),
            state.owned?.possessions?.map {
                it.finish
            }
        )
        assertEquals(InventoryFilter(cardId = "eevee"), inventory.filters.single())
        assertTrue(catalog.cardCalls.isEmpty())
        assertFalse(state.isLoading)
    }

    @Test
    fun aCardNotOwned_isReadFromTheCatalog() = runTest(dispatcher) {
        val viewModel = opened(page())

        assertEquals(listOf("eevee"), catalog.cardCalls)
        assertEquals(0, viewModel.state.value.owned?.total)
    }

    @Test
    fun aKnownCard_isShownAtOnce_withoutReadingTheCatalog() = runTest(dispatcher) {
        val viewModel = CardDetailViewModel(catalog, inventory)
        inventory.listResult = page()

        viewModel.open("mine", card("mine", "Mine", isLocal = true))

        assertEquals("Mine", viewModel.state.value.card?.name)
        advanceUntilIdle()
        assertTrue(catalog.cardCalls.isEmpty())
    }

    @Test
    fun everyPageOfPossessions_isRead() = runTest(dispatcher) {
        val viewModel = CardDetailViewModel(catalog, inventory)
        inventory.holdList()
        viewModel.open("eevee", null)
        advanceUntilIdle()
        inventory.listResult = page(normal, page = 2, total = 11)
        inventory.answerList(page(holo, page = 1, total = 11))
        advanceUntilIdle()

        assertEquals(listOf(1, 2), inventory.listCalls)
        assertEquals(2, viewModel.state.value.owned?.total)
    }

    @Test
    fun anUnknownCard_isNotFound() = runTest(dispatcher) {
        catalog.cardResult = CardResult.NotFound

        val viewModel = opened(page())

        assertTrue(viewModel.state.value.notFound)
        assertNull(viewModel.state.value.card)
    }

    @Test
    fun failures_areShown_andRetryReadsAgain() = runTest(dispatcher) {
        val viewModel = opened(InventoryResult.Failed(RequestFailure.NETWORK))
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)

        catalog.cardResult = CardResult.Failed(RequestFailure.SERVER)
        inventory.listResult = page()
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(RequestFailure.SERVER, viewModel.state.value.failure)

        catalog.cardResult = CardResult.Success(card())
        viewModel.refresh()
        advanceUntilIdle()
        assertNull(viewModel.state.value.failure)
        assertEquals("Eevee", viewModel.state.value.card?.name)
    }

    @Test
    fun openingTheSameCardAgain_readsItsPossessionsAgain() = runTest(dispatcher) {
        val viewModel = opened(page(holo))

        inventory.listResult = page(holo.copy(quantity = 3))
        viewModel.open("eevee", null)
        advanceUntilIdle()

        assertEquals(3, viewModel.state.value.owned?.total)
    }

    @Test
    fun changingAFinish_readsThePossessionsAgain() = runTest(dispatcher) {
        val viewModel = opened()
        inventory.changeResult = ChangeFinishResult.Success(holo.copy(finish = Finish.REVERSE))

        viewModel.startEditing(holo)
        viewModel.changeFinish(Finish.HOLO)
        assertTrue(inventory.changes.isEmpty())
        inventory.listResult = page(holo.copy(finish = Finish.REVERSE), normal)
        viewModel.changeFinish(Finish.REVERSE)
        advanceUntilIdle()

        assertEquals(listOf("p1" to Finish.REVERSE), inventory.changes)
        assertNull(viewModel.state.value.editing)
        assertEquals(
            listOf(Finish.NORMAL, Finish.REVERSE),
            viewModel.state.value.owned?.possessions?.map { it.finish }
        )
    }

    @Test
    fun aFailedReadAfterMerging_discardsOldPossessionsAndAllowsRetry() = runTest(dispatcher) {
        val viewModel = opened()
        val merged = normal.copy(quantity = 2)
        inventory.changeResult = ChangeFinishResult.Success(merged)
        inventory.listResult = InventoryResult.Failed(RequestFailure.NETWORK)

        viewModel.startEditing(holo)
        viewModel.changeFinish(Finish.NORMAL)
        advanceUntilIdle()

        assertNull(viewModel.state.value.editing)
        assertNull(viewModel.state.value.owned)
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        inventory.listResult = page(merged)
        viewModel.refresh()
        advanceUntilIdle()

        assertNull(viewModel.state.value.failure)
        assertEquals(listOf(merged), viewModel.state.value.owned?.possessions)
        assertEquals(1, inventory.changes.size)
    }

    @Test
    fun aRefusedChange_keepsTheDialogOpenWithItsReason() = runTest(dispatcher) {
        val viewModel = opened()
        val cases = mapOf(
            ChangeFinishResult.FinishNotAvailable to FinishError.NotAvailable,
            ChangeFinishResult.QuantityOverflow to FinishError.Overflow,
            ChangeFinishResult.Failed(RequestFailure.SERVER) to
                FinishError.Request(RequestFailure.SERVER),
            ChangeFinishResult.NotFound to FinishError.NotFound
        )

        cases.forEach { (result, error) ->
            inventory.changeResult = result
            viewModel.startEditing(holo)
            viewModel.changeFinish(Finish.REVERSE)
            advanceUntilIdle()
            assertEquals(error, viewModel.state.value.finishError)
            assertEquals(holo, viewModel.state.value.editing)
        }
    }

    @Test
    fun whileAChangeRuns_theDialogCannotBeClosedOrReopened() = runTest(dispatcher) {
        val viewModel = opened()
        inventory.holdChange()
        viewModel.startEditing(holo)
        viewModel.changeFinish(Finish.REVERSE)
        advanceUntilIdle()

        viewModel.stopEditing()
        viewModel.startEditing(normal)
        viewModel.changeFinish(Finish.HOLO)

        assertEquals(holo, viewModel.state.value.editing)
        assertEquals(1, inventory.changes.size)
        inventory.answerChange(ChangeFinishResult.FinishNotAvailable)
        advanceUntilIdle()
        viewModel.stopEditing()
        assertNull(viewModel.state.value.editing)
        viewModel.changeFinish(Finish.HOLO)
        assertEquals(1, inventory.changes.size)
    }

    @Test
    fun refreshBeforeOpening_doesNothing() = runTest(dispatcher) {
        val viewModel = CardDetailViewModel(catalog, inventory)

        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(inventory.listCalls.isEmpty())
    }

    @Test
    fun removing_asksFirst_andNothingIsRemovedBeforeTheConfirmation() = runTest(dispatcher) {
        val viewModel = opened()

        viewModel.askRemove(holo)
        assertEquals(holo, viewModel.state.value.pendingRemove)
        assertTrue(inventory.removals.isEmpty())
        viewModel.cancelRemove()

        assertNull(viewModel.state.value.pendingRemove)
        assertTrue(inventory.removals.isEmpty())
        viewModel.confirmRemove() // nothing pending any more
        assertTrue(inventory.removals.isEmpty())
    }

    @Test
    fun confirmingTheRemoval_readsThePossessionsAgain_onceTheServerAnswered() =
        runTest(dispatcher) {
            val viewModel = opened()
            inventory.holdRemove()
            viewModel.askRemove(holo)

            viewModel.confirmRemove()
            advanceUntilIdle()
            assertTrue(viewModel.state.value.isRemoving)
            // One removal at a time, and the dialog cannot be closed meanwhile.
            viewModel.confirmRemove()
            viewModel.cancelRemove()
            viewModel.askRemove(normal)
            assertEquals(listOf("p1"), inventory.removals)
            assertEquals(holo, viewModel.state.value.pendingRemove)

            inventory.listResult = page(normal)
            inventory.answerRemove(RemoveItemResult.Removed)
            advanceUntilIdle()

            assertNull(viewModel.state.value.pendingRemove)
            assertFalse(viewModel.state.value.isRemoving)
            assertEquals(listOf(normal), viewModel.state.value.owned!!.possessions)
        }

    @Test
    fun aPossessionAlreadyGone_countsAsRemoved() = runTest(dispatcher) {
        val viewModel = opened()
        inventory.removeResult = RemoveItemResult.NotFound
        viewModel.askRemove(holo)
        inventory.listResult = page(normal)

        viewModel.confirmRemove()
        advanceUntilIdle()

        assertNull(viewModel.state.value.pendingRemove)
        assertEquals(listOf(normal), viewModel.state.value.owned!!.possessions)
    }

    @Test
    fun aFailedRemoval_keepsTheDialogAndThePossession_andAnotherTryWorks() = runTest(dispatcher) {
        val viewModel = opened()
        inventory.removeResult = RemoveItemResult.Failed(RequestFailure.NETWORK)
        viewModel.askRemove(holo)

        viewModel.confirmRemove()
        advanceUntilIdle()

        assertEquals(holo, viewModel.state.value.pendingRemove)
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.removeFailure)
        assertEquals(listOf(normal, holo), viewModel.state.value.owned!!.possessions)

        inventory.removeResult = RemoveItemResult.Removed
        inventory.listResult = page(normal)
        viewModel.confirmRemove()
        advanceUntilIdle()
        assertNull(viewModel.state.value.pendingRemove)
        assertNull(viewModel.state.value.removeFailure)
    }
}
