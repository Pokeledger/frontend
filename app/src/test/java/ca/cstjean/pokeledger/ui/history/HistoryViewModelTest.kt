package ca.cstjean.pokeledger.ui.history

import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.history.HistoryOrder
import ca.cstjean.pokeledger.domain.history.HistoryQuery
import ca.cstjean.pokeledger.domain.history.HistoryResult
import ca.cstjean.pokeledger.domain.history.HistoryType
import ca.cstjean.pokeledger.domain.history.MovementKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
class HistoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun ids(viewModel: HistoryViewModel) = viewModel.state.value.events.map { it.id }

    @Test
    fun beforeTheFirstAnswer_itIsLoading_thenTheEventsAppear() = runTest(dispatcher) {
        val repository = FakeHistoryRepository(success(movement(3), movement(2), next = "c2"))
        repository.gate = CompletableDeferred()
        val viewModel = HistoryViewModel(repository)

        assertTrue(viewModel.state.value.isLoading)
        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoading)
        repository.gate!!.complete(Unit)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(listOf(3, 2), ids(viewModel))
        assertTrue(state.hasMore)
        assertFalse(state.isEmpty)
    }

    @Test
    fun aFilter_readsAgainFromTheStart_withoutTheEventsOfTheOtherQuery() = runTest(dispatcher) {
        val repository = FakeHistoryRepository(
            success(movement(3), movement(2), next = "c2"),
            success(movement(5, MovementKind.REMOVAL, delta = -1), next = "r5")
        )
        val viewModel = HistoryViewModel(repository)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.filterBy(HistoryType.REMOVAL)
        assertTrue(viewModel.state.value.isLoading)
        assertTrue(viewModel.state.value.events.isEmpty())
        advanceUntilIdle()

        assertEquals(listOf(5), ids(viewModel))
        assertEquals(HistoryType.REMOVAL, viewModel.state.value.query.type)
        assertEquals(listOf<String?>(null, null), repository.cursors)
        assertEquals(HistoryType.REMOVAL, repository.queries.last().type)
        assertEquals("r5", viewModel.state.value.nextCursor)
    }

    @Test
    fun theOrder_isChosen_andTheNextPagesKeepTheQuery() = runTest(dispatcher) {
        val repository = FakeHistoryRepository(
            success(movement(1), next = "c1"),
            success(movement(2), next = "c2"),
            success(movement(3))
        )
        val viewModel = HistoryViewModel(repository)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.sortBy(HistoryOrder.OLDEST_FIRST)
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        val asked = HistoryQuery(order = HistoryOrder.OLDEST_FIRST)
        assertEquals(listOf(HistoryQuery(), asked, asked), repository.queries)
        assertEquals(listOf<String?>(null, null, "c2"), repository.cursors)
        assertEquals(listOf(2, 3), ids(viewModel))
    }

    @Test
    fun choosingTheQueryAlreadyShown_readsNothing() = runTest(dispatcher) {
        val repository = FakeHistoryRepository(success(movement(1)))
        val viewModel = HistoryViewModel(repository)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.filterBy(null)
        viewModel.sortBy(HistoryOrder.NEWEST_FIRST)
        advanceUntilIdle()

        assertEquals(1, repository.queries.size)
        assertEquals(listOf(1), ids(viewModel))
    }

    @Test
    fun aFilterChosenWhileAPageIsRead_dropsThatPage() = runTest(dispatcher) {
        val repository = FakeHistoryRepository(
            success(movement(3), next = "c3"),
            success(movement(9, MovementKind.REMOVAL, delta = -1))
        )
        val viewModel = HistoryViewModel(repository)
        viewModel.refresh()
        advanceUntilIdle()
        repository.gate = CompletableDeferred()
        viewModel.loadMore()
        advanceUntilIdle()

        viewModel.filterBy(HistoryType.REMOVAL)
        repository.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(9), ids(viewModel))
    }

    @Test
    fun noEvents_isTheEmptyState_notAnError() = runTest(dispatcher) {
        val viewModel = HistoryViewModel(FakeHistoryRepository(success()))

        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isEmpty)
        assertNull(state.failure)
        assertFalse(state.isLoading)
        assertFalse(state.hasMore)
    }

    @Test
    fun aFailure_withNothingToShow_isTheErrorState_andRetryReadsAgain() = runTest(dispatcher) {
        val repository = FakeHistoryRepository(
            HistoryResult.Failed(RequestFailure.NETWORK),
            success(movement(1))
        )
        val viewModel = HistoryViewModel(repository)

        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isEmpty)

        viewModel.refresh()
        advanceUntilIdle()
        assertNull(viewModel.state.value.failure)
        assertEquals(listOf(1), ids(viewModel))
    }

    @Test
    fun theNextPage_isAppended_withTheCursorOfThePreviousOne() = runTest(dispatcher) {
        val repository = FakeHistoryRepository(
            success(movement(5), movement(4), next = "after-4"),
            success(movement(3), movement(2), next = "after-2"),
            success(movement(1), next = null)
        )
        val viewModel = HistoryViewModel(repository)

        viewModel.refresh()
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(5, 4, 3, 2, 1), ids(viewModel))
        assertEquals(listOf(null, "after-4", "after-2"), repository.cursors)
        assertFalse(viewModel.state.value.hasMore)
        // On the last page, asking for more reads nothing.
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(3, repository.cursors.size)
    }

    @Test
    fun aPageThatRepeatsAnEvent_neverShowsItTwice() = runTest(dispatcher) {
        val viewModel = HistoryViewModel(
            FakeHistoryRepository(
                success(movement(3), movement(2), next = "c"),
                success(movement(2), movement(1))
            )
        )

        viewModel.refresh()
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(3, 2, 1), ids(viewModel))
    }

    @Test
    fun whileAPageIsRead_anotherRequestForMoreIsIgnored() = runTest(dispatcher) {
        val repository = FakeHistoryRepository(
            success(movement(3), next = "c"),
            success(movement(2))
        )
        val viewModel = HistoryViewModel(repository)
        viewModel.refresh()
        advanceUntilIdle()

        repository.gate = CompletableDeferred()
        viewModel.loadMore()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoadingMore)
        viewModel.loadMore()
        advanceUntilIdle()
        repository.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(null, "c"), repository.cursors)
        assertEquals(listOf(3, 2), ids(viewModel))
    }

    @Test
    fun aFailedPage_keepsTheEvents_andRetrying_readsTheSamePage() = runTest(dispatcher) {
        val repository = FakeHistoryRepository(
            success(movement(3), next = "c"),
            HistoryResult.Failed(RequestFailure.SERVER),
            success(movement(2))
        )
        val viewModel = HistoryViewModel(repository)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(RequestFailure.SERVER, viewModel.state.value.moreFailure)
        assertNull(viewModel.state.value.failure)
        assertEquals(listOf(3), ids(viewModel))
        assertFalse(viewModel.state.value.isLoadingMore)

        viewModel.loadMore()
        advanceUntilIdle()
        assertNull(viewModel.state.value.moreFailure)
        assertEquals(listOf(3, 2), ids(viewModel))
        assertEquals(listOf(null, "c", "c"), repository.cursors)
    }

    @Test
    fun aPull_readsAgainFromTheNewest_keepingTheEventsUntilTheAnswer() = runTest(dispatcher) {
        val repository = FakeHistoryRepository(
            success(movement(3), next = "c"),
            success(movement(9), movement(3), next = "c")
        )
        val viewModel = HistoryViewModel(repository)
        viewModel.refresh()
        advanceUntilIdle()

        repository.gate = CompletableDeferred()
        viewModel.pullToRefresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isRefreshing)
        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf(3), ids(viewModel))
        // A pull while one runs is ignored.
        viewModel.pullToRefresh()
        advanceUntilIdle()
        repository.gate!!.complete(Unit)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isRefreshing)
        assertEquals(listOf(9, 3), ids(viewModel))
        assertEquals(listOf(null, null), repository.cursors)
    }

    @Test
    fun aFailedPull_keepsTheEventsWithTheMessage() = runTest(dispatcher) {
        val viewModel = HistoryViewModel(
            FakeHistoryRepository(
                success(movement(3)),
                HistoryResult.Failed(RequestFailure.NETWORK)
            )
        )
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.pullToRefresh()
        advanceUntilIdle()

        assertEquals(listOf(3), ids(viewModel))
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isRefreshing)
    }

    @Test
    fun aRefreshWhileAPageIsRead_startsOverFromTheNewest() = runTest(dispatcher) {
        val repository = FakeHistoryRepository(
            success(movement(5), next = "c"),
            success(movement(6), movement(5), next = "d")
        )
        val viewModel = HistoryViewModel(repository)
        viewModel.refresh()
        advanceUntilIdle()
        repository.gate = CompletableDeferred()
        viewModel.loadMore()
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()
        repository.gate!!.complete(Unit)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoadingMore)
        assertEquals("d", state.nextCursor)
        assertEquals(listOf(6, 5), ids(viewModel))
    }
}
