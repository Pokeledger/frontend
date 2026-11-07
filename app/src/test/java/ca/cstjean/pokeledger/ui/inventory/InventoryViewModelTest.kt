package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.SetShelf
import ca.cstjean.pokeledger.domain.inventory.ShelvesResult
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

    // « Par carte »: the possessions one by one (the extension view has its own tests, below).
    private fun TestScope.loaded(result: InventoryResult = page(holo, normal, other)) =
        InventoryViewModel(repository).also {
            repository.listResult = result
            it.refresh()
            advanceUntilIdle()
            it.onViewChange(byCard = true)
            advanceUntilIdle()
        }

    private fun shelf(
        key: String,
        name: String?,
        vararg possessions: Possession,
        count: Int = possessions.size
    ) = SetShelf(key, name, count, OwnedCard.group(possessions.toList()))

    private fun shelves(vararg shelves: SetShelf, page: Int = 1, total: Int = shelves.size) =
        ShelvesResult.Success(PagedResult(shelves.toList(), page, total))

    @Test
    fun beforeTheFirstAnswer_itIsLoading() = runTest(dispatcher) {
        repository.holdShelves()
        val viewModel = InventoryViewModel(repository)

        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isLoading)
        repository.answerShelves(shelves(shelf("sv3pt5", "151", holo)))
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
    }

    @Test
    fun eachFilter_readsThePageOneAgain() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.onRarityChange("Rare")
        advanceUntilIdle()
        viewModel.onFinishChange(Finish.HOLO)
        advanceUntilIdle()

        assertEquals(
            InventoryFilter(rarity = "Rare", finish = Finish.HOLO, sort = InventorySort.NAME),
            repository.filters.last()
        )
        assertTrue(repository.listCalls.all { it == 1 })

        viewModel.clearFilters()
        advanceUntilIdle()
        assertEquals(InventoryFilter(sort = InventorySort.NAME), repository.filters.last())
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
        viewModel.onRarityChange("old")
        advanceUntilIdle()

        repository.listResult = page(other)
        viewModel.onRarityChange(null)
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
        viewModel.onRarityChange("new")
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
    fun byDefault_theExtensionsAreRead_aPageAtATime_andNeverTheCardsOneByOne() =
        runTest(dispatcher) {
            val first = shelf("sv3pt5", "151", holo, normal, other, count = 7)
            val second =
                shelf(
                    "sv8pt5",
                    "Prismatic Evolutions",
                    Possession("p9", card("leafeon", "Leafeon"), Finish.NORMAL, 1)
                )
            repository.shelvesResult = shelves(first, second, total = 12)
            val viewModel = InventoryViewModel(repository)

            viewModel.refresh()
            advanceUntilIdle()

            val state = viewModel.state.value
            assertTrue(state.isByExtension)
            assertEquals(listOf(first, second), state.shelves)
            assertTrue(state.items.isEmpty())
            assertEquals(listOf(1), repository.shelfCalls)
            assertEquals(InventorySort.SET, repository.shelfFilters.last().sort)
            assertTrue(repository.listCalls.isEmpty())
            assertTrue(state.hasMore)

            repository.shelvesResult =
                shelves(shelf("sv1", "Scarlet & Violet", other), page = 2, total = 12)
            viewModel.loadMore()
            advanceUntilIdle()

            assertEquals(listOf(1, 2), repository.shelfCalls)
            assertEquals(
                listOf("sv3pt5", "sv8pt5", "sv1"),
                viewModel.state.value.shelves.map {
                    it.key
                }
            )
            assertFalse(viewModel.state.value.hasMore)
        }

    @Test
    fun noExtension_isEmpty_notAnError_andAFailureIsKeptUntilTheRetry() = runTest(dispatcher) {
        val viewModel = InventoryViewModel(repository)
        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isEmptyList)
        assertNull(viewModel.state.value.failure)

        repository.shelvesResult = ShelvesResult.Failed(RequestFailure.NETWORK)
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertTrue(viewModel.state.value.isEmptyList)

        repository.shelvesResult = shelves(shelf("sv3pt5", "151", holo))
        viewModel.refresh()
        advanceUntilIdle()
        assertNull(viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isEmptyList)
    }

    @Test
    fun aFailureOfTheNextPageOfExtensions_keepsTheOnesShown() = runTest(dispatcher) {
        repository.shelvesResult = shelves(shelf("sv3pt5", "151", holo), total = 12)
        val viewModel = InventoryViewModel(repository)
        viewModel.refresh()
        advanceUntilIdle()

        repository.shelvesResult = ShelvesResult.Failed(RequestFailure.SERVER)
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf("sv3pt5"), viewModel.state.value.shelves.map { it.key })
        assertEquals(RequestFailure.SERVER, viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isLoadingMore)
    }

    @Test
    fun anOlderPageOfExtensions_neverReplacesANewerView() = runTest(dispatcher) {
        val viewModel = InventoryViewModel(repository)
        repository.holdShelves()
        viewModel.refresh()
        advanceUntilIdle()

        repository.listResult = page(other)
        viewModel.onViewChange(byCard = true)
        advanceUntilIdle()
        repository.answerShelves(shelves(shelf("sv3pt5", "151", holo)))
        advanceUntilIdle()

        assertTrue(viewModel.state.value.shelves.isEmpty())
        assertEquals(listOf("jolteon"), viewModel.state.value.cards.map { it.card.id })
    }

    @Test
    fun theViewChange_readsTheOtherKind_andTheSortIsKeptAfterClearingTheFilters() =
        runTest(dispatcher) {
            val viewModel = loaded()
            assertEquals(InventorySort.NAME, repository.filters.last().sort)
            assertFalse(viewModel.state.value.isByExtension)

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

            repository.shelvesResult = shelves(shelf("sv3pt5", "151", holo))
            viewModel.onViewChange(byCard = false)
            advanceUntilIdle()
            assertTrue(viewModel.state.value.isByExtension)
            assertEquals(listOf("sv3pt5"), viewModel.state.value.shelves.map { it.key })
            assertTrue(viewModel.state.value.items.isEmpty())
        }

    @Test
    fun theQuantityOrder_switchesToTheCardView_andClearingItGivesBackWhatTheUserHad() =
        runTest(dispatcher) {
            // From the extensions.
            val fromExtensions = InventoryViewModel(repository)
            fromExtensions.refresh()
            advanceUntilIdle()
            fromExtensions.onQuantityOrderChange(InventorySort.QUANTITY_ASC)
            advanceUntilIdle()
            assertEquals(InventorySort.QUANTITY_ASC, repository.filters.last().sort)
            assertFalse(fromExtensions.state.value.isByExtension)
            fromExtensions.onQuantityOrderChange(InventorySort.QUANTITY)
            advanceUntilIdle()
            assertEquals(InventorySort.QUANTITY, repository.filters.last().sort)
            fromExtensions.onQuantityOrderChange(null)
            advanceUntilIdle()
            assertTrue(fromExtensions.state.value.isByExtension)

            // From the cards sorted by rarity: that sort comes back, and the quantity never replaces it.
            val viewModel = loaded()
            viewModel.onSortChange(InventorySort.RARITY)
            advanceUntilIdle()
            viewModel.onQuantityOrderChange(InventorySort.QUANTITY)
            advanceUntilIdle()
            viewModel.onViewChange(byCard = false)
            advanceUntilIdle()
            viewModel.onViewChange(byCard = true)
            advanceUntilIdle()
            assertEquals(InventorySort.RARITY, viewModel.state.value.filter.sort)
            viewModel.onQuantityOrderChange(InventorySort.QUANTITY_ASC)
            advanceUntilIdle()
            viewModel.onQuantityOrderChange(null)
            advanceUntilIdle()
            assertEquals(InventorySort.RARITY, viewModel.state.value.filter.sort)
            val reads = repository.filters.size
            viewModel.onQuantityOrderChange(null) // nothing to give back
            advanceUntilIdle()
            assertEquals(reads, repository.filters.size)
        }

    private companion object {
        const val DEBOUNCE_PAST_MILLIS = 400L
    }
}
