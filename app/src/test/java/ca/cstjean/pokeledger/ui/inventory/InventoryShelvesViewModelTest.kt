package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SharedPokemon
import ca.cstjean.pokeledger.domain.catalog.SharedSets
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.SetShelf
import ca.cstjean.pokeledger.domain.inventory.ShelfSort
import ca.cstjean.pokeledger.domain.inventory.ShelvesResult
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

/**
 * The Inventaire tab with its « Par extension » view (the default): the extensions are read a page at a time,
 * the view and the order of the cards (name, rarity, quantity) are kept. The generic list is in
 * [InventoryViewModelTest].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InventoryShelvesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeInventoryRepository()
    private val sets = SharedSets(FakeCatalogRepository())
    private val changes = InventoryChanges()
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

    private fun TestScope.loaded(result: InventoryResult = page(holo, normal, other)) =
        InventoryViewModel(repository, sets, changes, SharedPokemon(FakeCatalogRepository())).also {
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

    private fun page(vararg items: Possession, page: Int = 1, total: Int = items.size) =
        InventoryResult.Success(PagedResult(items.toList(), page, total))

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
            val viewModel =
                InventoryViewModel(
                    repository,
                    sets,
                    changes,
                    SharedPokemon(FakeCatalogRepository())
                )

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
        val viewModel =
            InventoryViewModel(repository, sets, changes, SharedPokemon(FakeCatalogRepository()))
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
        val viewModel =
            InventoryViewModel(repository, sets, changes, SharedPokemon(FakeCatalogRepository()))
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
        val viewModel =
            InventoryViewModel(repository, sets, changes, SharedPokemon(FakeCatalogRepository()))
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
            viewModel.onTextChange("eev")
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
            val fromExtensions =
                InventoryViewModel(
                    repository,
                    sets,
                    changes,
                    SharedPokemon(FakeCatalogRepository())
                )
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

    @Test
    fun theShelfQuantityOrder_ordersTheExtensions_andSurvivesClearingTheFilters() =
        runTest(dispatcher) {
            repository.shelvesResult = shelves(shelf("sv3pt5", "151", holo))
            val viewModel =
                InventoryViewModel(
                    repository,
                    sets,
                    changes,
                    SharedPokemon(FakeCatalogRepository())
                )
            viewModel.refresh()
            advanceUntilIdle()

            viewModel.onShelfSortChange(ShelfSort.CARDS)
            advanceUntilIdle()

            assertTrue(viewModel.state.value.isByExtension)
            assertEquals(ShelfSort.CARDS, repository.shelfFilters.last().shelfSort)
            assertTrue(repository.listCalls.isEmpty())

            viewModel.onTextChange("eev")
            advanceTimeBy(DEBOUNCE_PAST_MILLIS)
            advanceUntilIdle()
            viewModel.clearFilters()
            advanceUntilIdle()
            assertEquals(ShelfSort.CARDS, repository.shelfFilters.last().shelfSort)

            viewModel.onShelfSortChange(null)
            advanceUntilIdle()
            assertEquals(ShelfSort.NAME, repository.shelfFilters.last().shelfSort)
            assertTrue(viewModel.state.value.isByExtension)
        }

    private companion object {
        const val DEBOUNCE_PAST_MILLIS = 400L
    }
}
