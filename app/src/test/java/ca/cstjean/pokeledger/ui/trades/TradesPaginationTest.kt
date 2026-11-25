package ca.cstjean.pokeledger.ui.trades

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.trades.Direction
import ca.cstjean.pokeledger.domain.trades.ProposalStatus
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import ca.cstjean.pokeledger.domain.trades.TradeResult
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TradesPaginationTest {
    @Test
    fun aNewOfferSearchRetriesItsFirstPageWithoutKeepingThePreviousSearch() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val inventory = FakeInventoryRepository()
            val old = Possession("old", card(), Finish.HOLO, 3)
            inventory.listResult = InventoryResult.Success(PagedResult(listOf(old), 1, 2))
            val viewModel = NewOfferViewModel(inventory, TradeFakes())
            viewModel.open()
            advanceUntilIdle()
            inventory.listResult = InventoryResult.Success(PagedResult(emptyList(), 2, 2))
            viewModel.loadMore()
            advanceUntilIdle()
            inventory.listResult = InventoryResult.Failed(RequestFailure.NETWORK)
            viewModel.changeQuery("Pikachu")
            advanceUntilIdle()
            assertTrue(viewModel.state.value.possessions.isEmpty())
            val next = old.copy(id = "new", card = card("pikachu", "Pikachu"))
            inventory.listResult = InventoryResult.Success(PagedResult(listOf(next), 1, 1))
            viewModel.loadMore()
            advanceUntilIdle()
            assertEquals(listOf(1, 2, 1, 1), inventory.listCalls)
            assertEquals("Pikachu", inventory.filters.last().text)
            assertEquals(listOf(next), viewModel.state.value.possessions)
            assertEquals(null, viewModel.state.value.requestedPage)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun typingQuickly_asksTheServerOnceTheTypingPauses() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val inventory = FakeInventoryRepository()
            val old = Possession("old", card(), Finish.HOLO, 3)
            inventory.listResult = InventoryResult.Success(PagedResult(listOf(old), 1, 1))
            val viewModel = NewOfferViewModel(inventory, TradeFakes())
            viewModel.open()
            advanceUntilIdle()

            listOf("B", "Bu", "Bul", "Bulb").forEach {
                viewModel.changeQuery(it)
                advanceTimeBy(100)
            }
            // The old results are gone at once, before any answer.
            assertTrue(viewModel.state.value.possessions.isEmpty())
            assertEquals(listOf(1), inventory.listCalls)
            advanceUntilIdle()

            assertEquals(listOf(1, 1), inventory.listCalls)
            assertEquals("Bulb", inventory.filters.last().text)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun anOldRefreshCannotRestoreARemovedFriend() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val api = TradeFakes()
            val delayed = CompletableDeferred<Unit>()
            var delayRefresh = false
            val remote = object : TradeRepository by api {
                override suspend fun friendRequests(direction: Direction, page: Int) =
                    api.friendRequests(direction, page).also {
                        if (delayRefresh && direction == Direction.INCOMING) {
                            delayRefresh = false
                            delayed.await()
                        }
                    }
            }
            val viewModel = FriendsViewModel(remote)
            viewModel.open()
            advanceUntilIdle()
            delayRefresh = true
            viewModel.open()
            runCurrent()
            api.empty = true
            viewModel.remove(api.other)
            advanceUntilIdle()
            assertTrue(viewModel.state.value.friends.items.isEmpty())
            delayed.complete(Unit)
            advanceUntilIdle()
            assertTrue(viewModel.state.value.friends.items.isEmpty())
            assertEquals(FriendOutcome.REMOVED, viewModel.state.value.outcome)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun friendsAndRequestsRetryTheFailedRefreshInsteadOfTheNextPage() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val api = TradeFakes()
            val calls = mutableListOf<String>()
            val remote = object : TradeRepository by api {
                override suspend fun friends(page: Int) = api.friends(page).also {
                    calls +=
                        "friends:$page"
                }
                override suspend fun friendRequests(direction: Direction, page: Int) =
                    api.friendRequests(direction, page).also { calls += "${direction.name}:$page" }
            }
            val viewModel = FriendsViewModel(remote)
            viewModel.open()
            advanceUntilIdle()
            viewModel.moreFriends()
            viewModel.moreRequests(Direction.INCOMING)
            viewModel.moreRequests(Direction.OUTGOING)
            advanceUntilIdle()
            api.refusal = TradeResult.Failed(RequestFailure.NETWORK)
            viewModel.open()
            advanceUntilIdle()
            api.refusal = null
            calls.clear()
            viewModel.moreFriends()
            viewModel.moreRequests(Direction.INCOMING)
            viewModel.moreRequests(Direction.OUTGOING)
            advanceUntilIdle()
            assertEquals(listOf("friends:1", "INCOMING:1", "OUTGOING:1"), calls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun aFailedDirectionChangeRetriesItsFirstPageWithoutMixingLists() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val api = TradeFakes()
            val calls = mutableListOf<Pair<Direction, Int>>()
            val remote = object : TradeRepository by api {
                override suspend fun proposals(
                    direction: Direction,
                    status: ProposalStatus?,
                    page: Int
                ) = api.proposals(direction, status, page).also { calls += direction to page }
            }
            val viewModel = TradesViewModel(remote, api)
            viewModel.select(TradesSection.PROPOSALS)
            advanceUntilIdle()
            assertEquals(1, viewModel.state.value.proposals.items.size)
            api.refusal = TradeResult.Failed(RequestFailure.NETWORK)
            viewModel.changeDirection(Direction.OUTGOING)
            advanceUntilIdle()
            assertTrue(viewModel.state.value.proposals.items.isEmpty())
            api.refusal = null
            viewModel.loadMore()
            advanceUntilIdle()
            assertEquals(Direction.OUTGOING to 1, calls.last())
            api.refusal = TradeResult.Failed(RequestFailure.NETWORK)
            viewModel.loadMore()
            advanceUntilIdle()
            api.refusal = null
            viewModel.loadMore()
            advanceUntilIdle()
            assertEquals(
                listOf(Direction.OUTGOING to 2, Direction.OUTGOING to 2),
                calls.takeLast(2)
            )
        } finally {
            Dispatchers.resetMain()
        }
    }
}
