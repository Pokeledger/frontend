package ca.cstjean.pokeledger.ui.trades

import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.trades.Direction
import ca.cstjean.pokeledger.domain.trades.ProposalStatus
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import ca.cstjean.pokeledger.domain.trades.TradeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TradesPaginationTest {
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
