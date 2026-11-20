package ca.cstjean.pokeledger.ui.trades

import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TradeIdentityTest {
    @Test
    fun profileFailuresNeverClassifyOwnTradesAsSomeoneElsesAndCanBeRetried() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val failures = listOf(
                ProfileLoadResult.NetworkError to RequestFailure.NETWORK,
                ProfileLoadResult.ServerError to RequestFailure.SERVER,
                ProfileLoadResult.SessionExpired to RequestFailure.SESSION_EXPIRED
            )
            for ((failure, expected) in failures) {
                val api = TradeFakes()
                api.currentOffer = api.currentOffer.copy(owner = api.me)
                api.currentProposal =
                    api.currentProposal.copy(owner = api.me, requester = api.other)
                api.profileFailure = failure
                val offer = OfferViewModel(api, api)
                val proposal = ProposalViewModel(api, api)
                offer.open(api.currentOffer.id)
                proposal.open(api.currentProposal.id)
                advanceUntilIdle()
                assertNull(offer.state.value.offer)
                assertNull(proposal.state.value.proposal)
                assertTrue(proposal.state.value.actions.isEmpty())
                assertEquals(TradeProblem.Failed(expected), offer.state.value.loadProblem)
                assertEquals(TradeProblem.Failed(expected), proposal.state.value.loadProblem)

                api.profileFailure = null
                offer.open(api.currentOffer.id)
                proposal.open(api.currentProposal.id)
                advanceUntilIdle()
                assertTrue(offer.state.value.isOwn)
                assertEquals(
                    listOf(ProposalAction.ACCEPT, ProposalAction.REJECT),
                    proposal.state.value.actions
                )
                assertNull(offer.state.value.loadProblem)
                assertNull(proposal.state.value.loadProblem)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }
}
