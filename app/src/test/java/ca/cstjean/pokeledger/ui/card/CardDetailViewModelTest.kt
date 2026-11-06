package ca.cstjean.pokeledger.ui.card

import ca.cstjean.pokeledger.domain.catalog.CardResult
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityError
import ca.cstjean.pokeledger.domain.inventory.RemoveResult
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
        viewModel.selectFinish(Finish.HOLO)
        assertTrue(inventory.changes.isEmpty())
        inventory.listResult = page(holo.copy(finish = Finish.REVERSE), normal)
        viewModel.selectFinish(Finish.REVERSE)
        viewModel.saveEdits()
        advanceUntilIdle()

        assertEquals(listOf("p1" to Finish.REVERSE), inventory.changes)
        assertNull(viewModel.state.value.editing)
        assertEquals(
            listOf(Finish.NORMAL, Finish.REVERSE),
            viewModel.state.value.owned?.possessions?.map { it.finish }
        )
    }

    @Test
    fun aFailedReadAfterMerging_keepsTheConfirmedAnswerAndAllowsRetry() = runTest(dispatcher) {
        val viewModel = opened()
        val merged = normal.copy(quantity = 2)
        inventory.changeResult = ChangeFinishResult.Success(merged)
        inventory.listResult = InventoryResult.Failed(RequestFailure.NETWORK)

        viewModel.startEditing(holo)
        viewModel.selectFinish(Finish.NORMAL)
        viewModel.saveEdits()
        advanceUntilIdle()

        assertNull(viewModel.state.value.editing)
        assertEquals(listOf(merged), viewModel.state.value.owned?.possessions)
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
            viewModel.selectFinish(Finish.REVERSE)
            viewModel.saveEdits()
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
        viewModel.selectFinish(Finish.REVERSE)
        viewModel.saveEdits()
        advanceUntilIdle()

        viewModel.stopEditing()
        viewModel.startEditing(normal)
        viewModel.selectFinish(Finish.HOLO)
        viewModel.saveEdits()

        assertEquals(holo, viewModel.state.value.editing)
        assertEquals(1, inventory.changes.size)
        inventory.answerChange(ChangeFinishResult.FinishNotAvailable)
        advanceUntilIdle()
        viewModel.stopEditing()
        assertNull(viewModel.state.value.editing)
        viewModel.selectFinish(Finish.HOLO)
        viewModel.saveEdits()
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
    fun editing_prefillsTheValuesAndChangesNothingBeforeSaving() = runTest(dispatcher) {
        val viewModel = opened()
        viewModel.startEditing(holo)
        assertEquals("1", viewModel.state.value.quantity)
        assertEquals(Finish.HOLO, viewModel.state.value.selectedFinish)
        viewModel.changeQuantity("12000")
        viewModel.selectFinish(Finish.NORMAL)
        assertTrue(inventory.updates.isEmpty())
        viewModel.stopEditing()
        viewModel.saveEdits()
        assertTrue(inventory.updates.isEmpty())
    }

    @Test
    fun invalidQuantitiesAndFinishes_neverReachTheRepository() = runTest(dispatcher) {
        val viewModel = opened()
        viewModel.startEditing(holo)
        listOf("", "0", "-1", "1.5", "2147483648").forEach {
            viewModel.changeQuantity(it)
            viewModel.saveEdits()
            assertTrue(viewModel.state.value.quantityError != null)
        }
        viewModel.startEditing(holo.copy(card = card(finishes = listOf(Finish.HOLO))))
        viewModel.selectFinish(Finish.NORMAL)
        viewModel.saveEdits()
        advanceUntilIdle()
        assertEquals(FinishError.NotAvailable, viewModel.state.value.finishError)
        assertTrue(inventory.updates.isEmpty())
    }

    @Test
    fun aServerQuantityRefusal_keepsTheDraftAndOriginalPossessions() = runTest(dispatcher) {
        val viewModel = opened()
        viewModel.startEditing(holo)
        viewModel.changeQuantity("9")
        inventory.changeResult = ChangeFinishResult.InvalidQuantity(QuantityError.TOO_LARGE)
        viewModel.saveEdits()
        advanceUntilIdle()
        assertEquals("9", viewModel.state.value.quantity)
        assertEquals(QuantityError.TOO_LARGE, viewModel.state.value.quantityError)
        assertEquals(listOf(normal, holo), viewModel.state.value.owned?.possessions)
        assertEquals(holo, viewModel.state.value.editing)
    }

    @Test
    fun cancellingRemoval_preservesThePossessionWithoutARequest() = runTest(dispatcher) {
        val viewModel = opened()
        viewModel.startRemoving(holo)
        assertEquals(holo, viewModel.state.value.removing)
        viewModel.stopRemoving()
        viewModel.confirmRemoval()
        advanceUntilIdle()
        assertNull(viewModel.state.value.removing)
        assertTrue(inventory.removals.isEmpty())
        assertEquals(2, viewModel.state.value.owned?.total)
    }

    @Test
    fun confirmedRemoval_isSingleFlightAndSurvivesARefreshFailure() = runTest(dispatcher) {
        val viewModel = opened()
        inventory.holdRemove()
        inventory.listResult = InventoryResult.Failed(RequestFailure.NETWORK)
        viewModel.startRemoving(holo)
        viewModel.confirmRemoval()
        viewModel.confirmRemoval()
        advanceUntilIdle()
        viewModel.stopRemoving()
        viewModel.startEditing(normal)
        viewModel.startRemoving(normal)
        viewModel.refresh()
        viewModel.open("other", card("other"))
        viewModel.changeQuantity("9")
        viewModel.selectFinish(Finish.REVERSE)
        assertTrue(viewModel.state.value.isRemoving)
        assertEquals(holo, viewModel.state.value.removing)
        inventory.answerRemove(RemoveResult.Success)
        advanceUntilIdle()
        assertEquals(listOf("p1"), inventory.removals)
        assertEquals(listOf(normal), viewModel.state.value.owned?.possessions)
        assertNull(viewModel.state.value.removing)
        assertFalse(viewModel.state.value.isRemoving)
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
    }

    @Test
    fun aFailedRemoval_keepsThePossessionAndCanBeRetried() = runTest(dispatcher) {
        val viewModel = opened()
        inventory.removeResult = RemoveResult.Failed(RequestFailure.SERVER)
        viewModel.startRemoving(holo)
        viewModel.confirmRemoval()
        advanceUntilIdle()
        assertEquals(2, viewModel.state.value.owned?.total)
        assertEquals(FinishError.Request(RequestFailure.SERVER), viewModel.state.value.removeError)
        inventory.removeResult = RemoveResult.Success
        inventory.listResult = page(normal)
        viewModel.confirmRemoval()
        advanceUntilIdle()
        assertEquals(listOf(normal), viewModel.state.value.owned?.possessions)
    }

    @Test
    fun absentPossessions_areRemovedEvenWhenRefreshFails() = runTest(dispatcher) {
        val viewModel = opened()
        inventory.listResult = InventoryResult.Failed(RequestFailure.NETWORK)
        inventory.changeResult = ChangeFinishResult.NotFound
        viewModel.startEditing(holo)
        viewModel.saveEdits()
        advanceUntilIdle()
        assertEquals(listOf(normal), viewModel.state.value.owned?.possessions)
        assertEquals(FinishError.NotFound, viewModel.state.value.finishError)
        viewModel.saveEdits()
        assertEquals(1, inventory.updates.size)
        viewModel.stopEditing()
        viewModel.startRemoving(normal)
        inventory.removeResult = RemoveResult.NotFound
        viewModel.confirmRemoval()
        advanceUntilIdle()
        assertEquals(0, viewModel.state.value.owned?.total)
        assertEquals(FinishError.NotFound, viewModel.state.value.removeError)
        viewModel.confirmRemoval()
        assertEquals(1, inventory.removals.size)
    }

    @Test
    fun anOlderRead_cannotRestoreARemovedPossession() = runTest(dispatcher) {
        val viewModel = opened()
        inventory.holdList()
        viewModel.refresh()
        advanceUntilIdle()
        viewModel.startRemoving(holo)
        inventory.listResult = page(normal)
        viewModel.confirmRemoval()
        advanceUntilIdle()
        inventory.answerList(page(holo, normal))
        advanceUntilIdle()
        assertEquals(listOf(normal), viewModel.state.value.owned?.possessions)
    }

    @Test
    fun openingAnotherCard_doesNotReusePreviousDetails() = runTest(dispatcher) {
        val viewModel = opened()
        inventory.listResult = page()
        catalog.cardResult = CardResult.NotFound
        viewModel.open("unknown", null)
        advanceUntilIdle()
        assertNull(viewModel.state.value.card)
        assertTrue(viewModel.state.value.notFound)
        catalog.cardResult = CardResult.Success(card("unknown"))
        viewModel.refresh()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.notFound)
        assertEquals("unknown", viewModel.state.value.card?.id)
    }
}
