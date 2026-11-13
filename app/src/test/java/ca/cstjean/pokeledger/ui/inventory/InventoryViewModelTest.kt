package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SearchInputError
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.catalog.SharedSets
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.CollectionSummary
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityFilter
import ca.cstjean.pokeledger.domain.inventory.SummaryResult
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
 * The list of the Collection, filtered and sorted by the server: the Inventaire tab without its
 * « Par extension » view, so a list of cards. The extension view is in [InventoryShelvesViewModelTest].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InventoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeInventoryRepository()
    private val catalog = FakeCatalogRepository()
    private val sets = SharedSets(catalog)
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

    private fun page(vararg items: Possession, page: Int = 1, total: Int = items.size) =
        InventoryResult.Success(PagedResult(items.toList(), page, total))

    private fun TestScope.loaded(result: InventoryResult = page(holo, normal, other)) =
        CardListViewModel(repository, sets, changes).also {
            repository.listResult = result
            it.refresh()
            advanceUntilIdle()
        }

    @Test
    fun beforeTheFirstAnswer_itIsLoading() = runTest(dispatcher) {
        repository.holdList()
        val viewModel = CardListViewModel(repository, sets, changes)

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

        viewModel.onTextChange("e")
        advanceTimeBy(100)
        viewModel.onTextChange("ee")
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

        viewModel.onTextChange("Jolteon")
        viewModel.loadMore()
        advanceUntilIdle()
        viewModel.loadMore()

        assertEquals(listOf(1, 1), repository.listCalls)
        assertEquals(listOf(holo), viewModel.state.value.items)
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
    fun aPokedexNumber_isSentAsSuch_andAnInvalidOneSendsNothing() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.onFieldChange(SearchField.POKEDEX_NUMBER)
        advanceUntilIdle()
        viewModel.onTextChange("133")
        advanceUntilIdle()

        assertEquals(133, repository.filters.last().pokedexNumber)
        assertNull(repository.filters.last().name)

        val calls = repository.filters.size
        viewModel.onTextChange("2000")
        advanceUntilIdle()

        assertEquals(calls, repository.filters.size)
        assertEquals(SearchInputError.INVALID_POKEDEX_NUMBER, viewModel.state.value.inputError)
        assertFalse(viewModel.state.value.isLoading)
        assertTrue(viewModel.state.value.items.isEmpty())
    }

    @Test
    fun theQuantityAndTheOrder_areSent_andClearingKeepsTheOrderAndTheField() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.onQuantityChange(QuantityFilter.Exactly(1))
        advanceUntilIdle()
        viewModel.onSortChange(InventorySort.SET)
        advanceUntilIdle()
        viewModel.onFieldChange(SearchField.POKEDEX_NUMBER)
        advanceUntilIdle()

        assertEquals(
            InventoryFilter(
                field = SearchField.POKEDEX_NUMBER,
                quantity = QuantityFilter.Exactly(1),
                sort = InventorySort.SET
            ),
            repository.filters.last()
        )
        viewModel.clearFilters()
        advanceUntilIdle()
        assertEquals(
            InventoryFilter(field = SearchField.POKEDEX_NUMBER, sort = InventorySort.SET),
            repository.filters.last()
        )
    }

    @Test
    fun theInventory_neverAsksForASummary() = runTest(dispatcher) {
        loaded()

        assertTrue(repository.summaryFilters.isEmpty())
    }

    @Test
    fun pullToRefresh_keepsTheCardsUntilTheNewValuesArrive() = runTest(dispatcher) {
        val viewModel = loaded(page(holo, normal))
        repository.holdList()

        viewModel.pullToRefresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isRefreshing)
        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf(holo, normal), viewModel.state.value.items)

        // Another phone added a copy: the refresh shows the new quantity and its double.
        val more = holo.copy(quantity = 3, duplicates = 2)
        repository.answerList(page(more, normal))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isRefreshing)
        assertEquals(listOf(more, normal), viewModel.state.value.items)
        assertEquals(2, viewModel.state.value.cards.single().duplicates)
    }

    @Test
    fun aFailedPull_keepsTheCards_andShowsTheError() = runTest(dispatcher) {
        val viewModel = loaded(page(holo))
        repository.listResult = InventoryResult.Failed(RequestFailure.NETWORK)

        viewModel.pullToRefresh()
        advanceUntilIdle()

        assertEquals(listOf(holo), viewModel.state.value.items)
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isRefreshing)
    }

    @Test
    fun pullingWithoutCards_isAPlainRefresh_andIsIgnoredWhileLoading() = runTest(dispatcher) {
        val viewModel = loaded(InventoryResult.Failed(RequestFailure.SERVER))
        repository.holdList()

        viewModel.pullToRefresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoading)
        viewModel.pullToRefresh()
        advanceUntilIdle()

        assertEquals(listOf(1, 1), repository.listCalls)
        repository.answerList(page(holo))
        advanceUntilIdle()
        assertEquals(listOf(holo), viewModel.state.value.items)
    }

    @Test
    fun aPull_isIgnoredWhileAnotherRuns_andBlocksPagination() = runTest(dispatcher) {
        val viewModel = loaded(page(holo, total = 25))
        repository.holdList()

        viewModel.pullToRefresh()
        viewModel.pullToRefresh()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(1, 1), repository.listCalls)
        repository.answerList(page(normal, total = 25))
        advanceUntilIdle()
        assertEquals(listOf(normal), viewModel.state.value.items)
        assertTrue(viewModel.state.value.hasMore)
    }

    @Test
    fun aFilterChangedDuringAPull_winsOverThePull() = runTest(dispatcher) {
        val viewModel = loaded(page(holo))
        repository.holdList()
        viewModel.pullToRefresh()
        advanceUntilIdle()

        repository.listResult = page(other)
        viewModel.onSetChange("sv1")
        advanceUntilIdle()
        repository.answerList(page(normal))
        advanceUntilIdle()

        assertEquals(listOf(other), viewModel.state.value.items)
        assertFalse(viewModel.state.value.isRefreshing)
    }

    private fun TestScope.duplicates(result: InventoryResult = page(holo, normal)) =
        DuplicatesViewModel(
            repository,
            sets,
            changes
        ).also {
            repository.listResult = result
            it.refresh()
            advanceUntilIdle()
        }

    @Test
    fun theDuplicates_askForTwoCopiesPerFinish_withTheirSummary() = runTest(dispatcher) {
        repository.summaryResult = SummaryResult.Success(CollectionSummary(5, 1, 3))
        val viewModel = duplicates()

        viewModel.onSetChange("sv3pt5")
        advanceUntilIdle()

        val sent = InventoryFilter(setId = "sv3pt5", quantity = QuantityFilter.DUPLICATES)
        assertEquals(sent, repository.filters.last())
        assertEquals(sent, repository.summaryFilters.last())
        assertEquals(CollectionSummary(5, 1, 3), viewModel.state.value.summary)
        // The filter of the user stays without quantity: "no match" versus "no duplicate".
        assertNull(viewModel.state.value.filter.quantity)
    }

    @Test
    fun aFailedSummary_isShownApart_andAPullReadsItAgain() = runTest(dispatcher) {
        repository.summaryResult = SummaryResult.Failed(RequestFailure.NETWORK)
        val viewModel = duplicates()

        assertTrue(viewModel.state.value.summaryFailed)
        assertNull(viewModel.state.value.summary)
        assertEquals(2, viewModel.state.value.items.size)

        repository.summaryResult = SummaryResult.Success(CollectionSummary(5, 1, 3))
        viewModel.pullToRefresh()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.summaryFailed)
        assertEquals(3L, viewModel.state.value.summary?.duplicates)
    }

    @Test
    fun anOlderSummary_neverReplacesTheSummaryOfNewerFilters() = runTest(dispatcher) {
        val viewModel = duplicates()
        repository.holdSummary()
        viewModel.onSetChange("old")
        advanceUntilIdle()

        repository.summaryResult = SummaryResult.Success(CollectionSummary(2, 1, 1))
        viewModel.onSetChange(null)
        advanceUntilIdle()
        repository.answerSummary(SummaryResult.Success(CollectionSummary(9, 9, 9)))
        advanceUntilIdle()

        assertEquals(CollectionSummary(2, 1, 1), viewModel.state.value.summary)
    }

    @Test
    fun theNextPageOfDuplicates_keepsTheDuplicateFilter() = runTest(dispatcher) {
        val viewModel = duplicates(page(holo, total = 25))

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(1, 2), repository.listCalls)
        assertEquals(QuantityFilter.DUPLICATES, repository.filters.last().quantity)
    }

    @Test
    fun theFirstShow_readsTheList_andShowingAgainKeepsThePagesAndTheScroll() = runTest(dispatcher) {
        val viewModel = CardListViewModel(repository, sets, changes)
        repository.listResult = page(holo, total = 25)
        viewModel.onShown()
        advanceUntilIdle()
        repository.listResult = page(normal, page = 2, total = 25)
        viewModel.loadMore()
        advanceUntilIdle()
        val listId = viewModel.state.value.listId
        viewModel.saveScroll(listId, index = 7, offset = 12)

        // Coming back from a card: nothing changed in the app.
        viewModel.onShown()
        advanceUntilIdle()

        assertEquals(listOf(1, 2), repository.listCalls)
        assertEquals(listOf(holo, normal), viewModel.state.value.items)
        assertEquals(GridScroll(listId, 7, 12), viewModel.state.value.initialScroll)
    }

    @Test
    fun aChangeMadeInTheApp_isReadWhenTheListIsShownAgain_keepingTheCardsMeanwhile() =
        runTest(dispatcher) {
            val viewModel = CardListViewModel(repository, sets, changes)
            repository.listResult = page(holo)
            viewModel.onShown()
            advanceUntilIdle()

            changes.changed()
            repository.holdList()
            viewModel.onShown()
            advanceUntilIdle()
            assertTrue(viewModel.state.value.isRefreshing)
            assertEquals(listOf(holo), viewModel.state.value.items)

            val more = holo.copy(quantity = 4, duplicates = 3)
            repository.answerList(page(more))
            advanceUntilIdle()
            assertEquals(listOf(more), viewModel.state.value.items)

            viewModel.onShown()
            advanceUntilIdle()
            assertEquals(listOf(1, 1), repository.listCalls)
        }

    @Test
    fun aChangeWithoutCards_orAFailure_readsTheListFromScratch() = runTest(dispatcher) {
        val viewModel = CardListViewModel(repository, sets, changes)
        repository.listResult = page()
        viewModel.onShown()
        advanceUntilIdle()

        changes.changed()
        repository.listResult = page(holo)
        viewModel.onShown()
        advanceUntilIdle()
        assertEquals(listOf(holo), viewModel.state.value.items)

        val failed = CardListViewModel(repository, sets, changes)
        repository.listResult = InventoryResult.Failed(RequestFailure.NETWORK)
        failed.onShown()
        advanceUntilIdle()
        repository.listResult = page(normal)
        failed.onShown()
        advanceUntilIdle()
        assertEquals(listOf(normal), failed.state.value.items)
    }

    @Test
    fun aChangeDuringALoad_readsTheListAgain() = runTest(dispatcher) {
        val viewModel = CardListViewModel(repository, sets, changes)
        repository.holdList()
        viewModel.onShown()
        advanceUntilIdle()

        changes.changed()
        repository.listResult = page(normal)
        viewModel.onShown()
        advanceUntilIdle()
        repository.answerList(page(holo))
        advanceUntilIdle()

        assertEquals(listOf(normal), viewModel.state.value.items)
    }

    @Test
    fun newCriteria_startAtTheTop() = runTest(dispatcher) {
        val viewModel = loaded()
        val first = viewModel.state.value.listId
        viewModel.saveScroll(first, 9, 3)

        viewModel.onSetChange("sv1")
        advanceUntilIdle()
        // The grid of the old list saves its position while it leaves: it is not reused.
        viewModel.saveScroll(first, 9, 3)

        val state = viewModel.state.value
        assertTrue(state.listId > first)
        assertEquals(GridScroll(state.listId), state.initialScroll)
    }

    @Test
    fun aPull_keepsTheScrollPosition() = runTest(dispatcher) {
        val viewModel = loaded(page(holo, normal))
        val listId = viewModel.state.value.listId
        viewModel.saveScroll(listId, 1, 0)

        viewModel.pullToRefresh()
        advanceUntilIdle()

        assertEquals(GridScroll(listId, 1, 0), viewModel.state.value.initialScroll)
    }

    @Test
    fun duplicatesReadExtensionsOnlyWhenTheirFilterIsOpened() = runTest(dispatcher) {
        val viewModel = DuplicatesViewModel(repository, sets, changes)
        viewModel.onShown()
        advanceUntilIdle()
        assertEquals(0, catalog.setsCalls)
        viewModel.requestSets()
        viewModel.requestSets()
        advanceUntilIdle()
        assertEquals(1, catalog.setsCalls)
        viewModel.requestSets()
        advanceUntilIdle()
        assertEquals(1, catalog.setsCalls)
    }

    @Test
    fun theTwoTabs_readTheExtensionsOnce() = runTest(dispatcher) {
        loaded()
        duplicates()

        assertEquals(1, catalog.setsCalls)
    }

    private fun possessions(from: Int, count: Int) = (from until from + count).map {
        Possession("p$it", card(id = "c$it", name = "Card $it"), Finish.NORMAL, 1)
    }

    // Shows the inventory, then loads [pages] pages of 10 possessions out of [total].
    private fun TestScope.scrolledTo(pages: Int, total: Int) =
        CardListViewModel(repository, sets, changes).also { viewModel ->
            repository.listResult =
                InventoryResult.Success(PagedResult(possessions(1, 10), 1, total))
            viewModel.onShown()
            advanceUntilIdle()
            for (page in 2..pages) {
                repository.listResult = InventoryResult.Success(
                    PagedResult(possessions((page - 1) * 10 + 1, 10), page, total)
                )
                viewModel.loadMore()
                advanceUntilIdle()
            }
        }

    @Test
    fun afterAChange_everyLoadedPageIsReadAgain_andTheNextPageFollows() = runTest(dispatcher) {
        val viewModel = scrolledTo(pages = 3, total = 100)
        assertEquals(30, viewModel.state.value.items.size)

        changes.changed()
        val updated = possessions(1, 30).map { it.copy(quantity = 2, duplicates = 1) }
        repository.listResult = InventoryResult.Success(PagedResult(updated, 1, 100))
        viewModel.onShown()
        advanceUntilIdle()

        assertEquals(50, repository.pageSizes.last())
        assertEquals(updated, viewModel.state.value.items)
        assertEquals(3, viewModel.state.value.page)
        assertTrue(viewModel.state.value.hasMore)

        repository.listResult = InventoryResult.Success(PagedResult(possessions(31, 10), 4, 100))
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(4, repository.listCalls.last())
        assertEquals(10, repository.pageSizes.last())
        assertEquals(40, viewModel.state.value.items.size)
    }

    @Test
    fun aDeepList_isReadAgainInPagesOf50_keepingOnlyWhatWasLoaded() = runTest(dispatcher) {
        val viewModel = scrolledTo(pages = 6, total = 200)
        val calls = repository.listCalls.size

        repository.listResult = InventoryResult.Success(PagedResult(possessions(1, 50), 1, 200))
        viewModel.pullToRefresh()
        advanceUntilIdle()

        assertEquals(listOf(1, 2), repository.listCalls.drop(calls))
        assertEquals(listOf(50, 50), repository.pageSizes.drop(calls))
        assertEquals(60, viewModel.state.value.items.size)
        assertEquals(6, viewModel.state.value.page)
    }

    @Test
    fun aListThatShrank_endsWhereTheServerEnds() = runTest(dispatcher) {
        val viewModel = scrolledTo(pages = 3, total = 30)

        // Cards removed on another phone: 25 left.
        repository.listResult = InventoryResult.Success(PagedResult(possessions(1, 25), 1, 25))
        viewModel.pullToRefresh()
        advanceUntilIdle()

        assertEquals(25, viewModel.state.value.items.size)
        assertEquals(3, viewModel.state.value.page)
        assertFalse(viewModel.state.value.hasMore)
    }

    @Test
    fun aPull_readsTheExtensionsAgain_andAFailureKeepsThem() = runTest(dispatcher) {
        val viewModel = loaded(page(holo))
        assertEquals(1, catalog.setsCalls)

        catalog.setsResult = SetsResult.Success(listOf(CardSet("new", "New Set")))
        viewModel.pullToRefresh()
        advanceUntilIdle()
        assertEquals(listOf("new"), viewModel.state.value.sets.map { it.id })

        catalog.setsResult = SetsResult.Failed(RequestFailure.NETWORK)
        viewModel.pullToRefresh()
        advanceUntilIdle()
        assertEquals(listOf("new"), viewModel.state.value.sets.map { it.id })
        assertEquals(3, catalog.setsCalls)
    }

    @Test
    fun aVeryDeepList_isReadAgainInFiveRequestsAtMost_thenThePaginationGoesOn() =
        runTest(dispatcher) {
            val viewModel = scrolledTo(pages = 30, total = 400)
            val calls = repository.listCalls.size

            repository.listResult =
                InventoryResult.Success(PagedResult(possessions(1, 50), 1, 400))
            viewModel.pullToRefresh()
            advanceUntilIdle()

            assertEquals(listOf(1, 2, 3, 4, 5), repository.listCalls.drop(calls))
            assertTrue(repository.pageSizes.drop(calls).all { it == 50 })
            assertEquals(250, viewModel.state.value.items.size)
            assertEquals(25, viewModel.state.value.page)
            assertTrue(viewModel.state.value.hasMore)

            repository.listResult =
                InventoryResult.Success(PagedResult(possessions(251, 10), 26, 400))
            viewModel.loadMore()
            advanceUntilIdle()
            assertEquals(26, repository.listCalls.last())
            assertEquals(260, viewModel.state.value.items.size)
        }

    @Test
    fun aChangeDuringARefresh_restartsIt_keepingTheCardsAndThePosition() = runTest(dispatcher) {
        val viewModel = loaded(page(holo))
        val listId = viewModel.state.value.listId
        repository.holdList()
        viewModel.pullToRefresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isRefreshing)

        changes.changed()
        val more = holo.copy(quantity = 5, duplicates = 4)
        repository.listResult = page(more)
        viewModel.onShown()
        advanceUntilIdle()
        repository.answerList(page(normal))
        advanceUntilIdle()

        assertEquals(listOf(more), viewModel.state.value.items)
        assertEquals(listId, viewModel.state.value.listId)
        assertFalse(viewModel.state.value.isRefreshing)
    }
}

private class CardListViewModel(
    repository: InventoryRepository,
    sets: SharedSets,
    changes: InventoryChanges
) : CollectionListViewModel(
    repository,
    sets,
    changes,
    fixedQuantity = null,
    withSummary = false,
    withShelves = false
)
