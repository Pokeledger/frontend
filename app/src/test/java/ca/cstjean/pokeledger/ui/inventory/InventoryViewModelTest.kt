package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
    private val catalog = FakeCatalogRepository()
    private val holo = Possession("p1", card(), Finish.HOLO, 2)
    private val normal = Possession("p2", card(), Finish.NORMAL, 3)
    private val other = Possession("p3", card(id = "jolteon", name = "Jolteon"), Finish.NORMAL, 1)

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

    private fun TestScope.loaded(result: InventoryResult = page(holo, normal, other)) =
        InventoryViewModel(repository, catalog).also {
            repository.listResult = result
            it.refresh()
            advanceUntilIdle()
        }

    @Test
    fun beforeTheFirstAnswer_itIsLoading() = runTest(dispatcher) {
        repository.holdList()
        val viewModel = InventoryViewModel(repository, catalog)

        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isLoading)
        repository.answerList(page(holo))
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun thePossessions_areShownOneTilePerCard() = runTest(dispatcher) {
        val viewModel = loaded()

        val cards = viewModel.state.value.cards
        assertEquals(listOf("eevee", "jolteon"), cards.map { it.card.id })
        assertEquals(5, cards[0].total)
        assertEquals(listOf(Finish.NORMAL, Finish.HOLO), cards[0].possessions.map { it.finish })
        assertEquals(
            listOf(CardSet("sv3pt5", "151"), CardSet("old", "Old Set", false)),
            viewModel.state.value.sets
        )
    }

    @Test
    fun theExtensions_areReadOnce_andAFailureIsTriedAgain() = runTest(dispatcher) {
        catalog.setsResult = SetsResult.Failed(RequestFailure.NETWORK)
        val viewModel = loaded()
        assertTrue(viewModel.state.value.sets.isEmpty())

        catalog.setsResult = SetsResult.Success(listOf(CardSet("a", "A")))
        viewModel.refresh()
        advanceUntilIdle()
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf("a"), viewModel.state.value.sets.map { it.id })
        assertEquals(2, catalog.setsCalls)
    }

    @Test
    fun eachFilter_readsThePageOneAgain() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.onSetChange("sv3pt5")
        advanceUntilIdle()
        viewModel.onRarityChange("Rare")
        advanceUntilIdle()
        viewModel.onFinishChange(Finish.HOLO)
        advanceUntilIdle()

        assertEquals(
            InventoryFilter(setId = "sv3pt5", rarity = "Rare", finish = Finish.HOLO),
            repository.filters.last()
        )
        assertTrue(repository.listCalls.all { it == 1 })

        viewModel.clearFilters()
        advanceUntilIdle()
        assertEquals(InventoryFilter(), repository.filters.last())
    }

    @Test
    fun theNameSearch_waitsForAPauseInTheTyping() = runTest(dispatcher) {
        val viewModel = loaded()
        val calls = repository.filters.size

        viewModel.onNameChange("e")
        advanceTimeBy(100)
        viewModel.onNameChange("ee")
        advanceUntilIdle()

        assertEquals(calls + 1, repository.filters.size)
        assertEquals("ee", repository.filters.last().name)
        assertEquals("ee", viewModel.state.value.filter.name)
    }

    @Test
    fun anOlderAnswer_neverReplacesANewerFilter() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdList()
        viewModel.onSetChange("old")
        advanceUntilIdle()

        repository.listResult = page(other)
        viewModel.onSetChange(null)
        advanceUntilIdle()
        repository.answerList(page(holo))
        advanceUntilIdle()

        assertEquals(listOf("jolteon"), viewModel.state.value.cards.map { it.card.id })
    }

    @Test
    fun aFailureWithoutItems_isAnError_andRetryReadsAgain() = runTest(dispatcher) {
        val viewModel = loaded(InventoryResult.Failed(RequestFailure.NETWORK))

        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertTrue(viewModel.state.value.items.isEmpty())

        repository.listResult = page(holo)
        viewModel.refresh()
        advanceUntilIdle()
        assertNull(viewModel.state.value.failure)
        assertEquals(1, viewModel.state.value.items.size)
    }

    @Test
    fun changingFilters_blocksPaginationUntilTheNewFirstPageArrives() = runTest(dispatcher) {
        val viewModel = loaded(page(holo, total = 25))
        repository.holdList()

        viewModel.onNameChange("Jolteon")
        viewModel.loadMore()
        advanceUntilIdle()
        viewModel.loadMore()

        assertEquals(listOf(1, 1), repository.listCalls)
        assertTrue(viewModel.state.value.items.isEmpty())
        assertTrue(viewModel.state.value.isLoading)
        repository.answerList(page(other, total = 25))
        advanceUntilIdle()
        repository.listResult = page(normal, page = 2, total = 25)
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(other, normal), viewModel.state.value.items)
    }

    @Test
    fun aFailedFilterAfterCancellingPagination_canRetryPageOne() = runTest(dispatcher) {
        val viewModel = loaded(page(holo, total = 25))
        repository.holdList()
        viewModel.loadMore()
        advanceUntilIdle()

        repository.listResult = InventoryResult.Failed(RequestFailure.NETWORK)
        viewModel.onSetChange("new")
        advanceUntilIdle()
        viewModel.loadMore()
        assertEquals(listOf(1, 2, 1), repository.listCalls)
        assertFalse(viewModel.state.value.isLoadingMore)
        assertFalse(viewModel.state.value.hasMore)

        repository.listResult = page(other)
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(listOf(other), viewModel.state.value.items)
        assertNull(viewModel.state.value.failure)
    }

    @Test
    fun loadMore_appendsTheNextPage_andMergesACardSplitOverTwoPages() = runTest(dispatcher) {
        val viewModel = loaded(page(holo, page = 1, total = 11))
        assertTrue(viewModel.state.value.hasMore)

        repository.listResult = page(normal, page = 2, total = 11)
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(1, 2), repository.listCalls.takeLast(2))
        assertEquals(1, viewModel.state.value.cards.size)
        assertEquals(5, viewModel.state.value.cards.single().total)
        assertFalse(viewModel.state.value.hasMore)
    }

    @Test
    fun loadMore_isIgnoredWithoutMore_andAFailureKeepsThePagesShown() = runTest(dispatcher) {
        val viewModel = loaded(page(holo, page = 1, total = 1))
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(1, repository.listCalls.size)

        val more = loaded(page(holo, page = 1, total = 20))
        repository.listResult = InventoryResult.Failed(RequestFailure.SERVER)
        more.loadMore()
        advanceUntilIdle()

        assertEquals(RequestFailure.SERVER, more.state.value.failure)
        assertEquals(1, more.state.value.items.size)
        assertFalse(more.state.value.isLoadingMore)
    }

    @Test
    fun anOlderNextPage_isDroppedWhenAFilterChanged() = runTest(dispatcher) {
        val viewModel = loaded(page(holo, page = 1, total = 20))
        repository.holdList()
        viewModel.loadMore()
        advanceUntilIdle()
        repository.listResult = page(other)
        viewModel.onFinishChange(Finish.NORMAL)
        advanceUntilIdle()

        repository.answerList(page(normal, page = 2, total = 20))
        advanceUntilIdle()

        assertEquals(listOf("jolteon"), viewModel.state.value.cards.map { it.card.id })
    }

    @Test
    fun byDefault_theCardsAreGroupedByExtension_andClearingTheFiltersKeepsTheChosenWay() =
        runTest(dispatcher) {
            val viewModel = loaded()
            assertEquals(InventorySort.SET, repository.filters.last().sort)

            viewModel.onViewChange(byCard = true)
            advanceUntilIdle()
            assertEquals(InventorySort.NAME, repository.filters.last().sort)
            viewModel.onSortChange(InventorySort.QUANTITY)
            advanceUntilIdle()
            viewModel.onNameChange("eev")
            advanceTimeBy(DEBOUNCE_PAST_MILLIS)
            advanceUntilIdle()
            viewModel.clearFilters()
            advanceUntilIdle()

            // The order is not a filter: it survives « Effacer les filtres ».
            assertEquals(InventoryFilter(sort = InventorySort.QUANTITY), repository.filters.last())
            assertTrue(viewModel.state.value.filter.isEmpty)
        }

    @Test
    fun comingBackToTheExtensionView_thenToTheCardView_remembersTheLastSort() =
        runTest(dispatcher) {
            val viewModel = loaded()

            viewModel.onSortChange(InventorySort.RARITY)
            advanceUntilIdle()
            viewModel.onViewChange(byCard = false)
            advanceUntilIdle()
            assertEquals(InventorySort.SET, viewModel.state.value.filter.sort)
            viewModel.onViewChange(byCard = true)
            advanceUntilIdle()

            assertEquals(InventorySort.RARITY, viewModel.state.value.filter.sort)
            // Choosing the extension sort from the list is the same as the extension view.
            viewModel.onSortChange(InventorySort.SET)
            advanceUntilIdle()
            assertEquals(InventorySort.SET, viewModel.state.value.filter.sort)
            assertTrue(repository.listCalls.all { it == 1 })
        }

    @Test
    fun theGroups_followTheExtensions_andPutThePersonalCardsTogether() = runTest(dispatcher) {
        val first = Possession("a", card("c1", "Eevee"), Finish.NORMAL, 1)
        val second = Possession("b", card("c2", "Jolteon"), Finish.NORMAL, 1)
        val mine =
            Possession("c", card("mine", "Pikachu des Alpes", isLocal = true), Finish.NORMAL, 1)
        val viewModel = loaded(page(first, second, mine))

        val groups = viewModel.state.value.groups

        assertEquals(listOf("151", null), groups.map { it.setName })
        assertEquals(listOf("c1", "c2"), groups[0].cards.map { it.card.id })
        assertEquals(listOf("mine"), groups[1].cards.map { it.card.id })
        assertEquals(InventoryUiState.PERSONAL, groups[1].key)
    }

    private companion object {
        const val DEBOUNCE_PAST_MILLIS = 400L
    }
}
