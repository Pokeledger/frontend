package ca.cstjean.pokeledger.ui.trades

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.profile.PublicProfileResult
import ca.cstjean.pokeledger.domain.trades.Direction
import ca.cstjean.pokeledger.domain.trades.OfferQuery
import ca.cstjean.pokeledger.domain.trades.OfferStatus
import ca.cstjean.pokeledger.domain.trades.ProposalItem
import ca.cstjean.pokeledger.domain.trades.ProposalStatus
import ca.cstjean.pokeledger.domain.trades.TradeProposal
import ca.cstjean.pokeledger.domain.trades.TradeRefusal
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import ca.cstjean.pokeledger.domain.trades.TradeResult
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.profile.ProfileRoute
import ca.cstjean.pokeledger.ui.profile.ProfileTags
import ca.cstjean.pokeledger.ui.profile.ProfileViewModel
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLooper

private const val SEARCH_PAUSE_MILLIS = 400L

/** Real routes and ViewModels: account privacy, server failures and mutations, without network or delays. */
@RunWith(AndroidJUnit4::class)
class TradeFlowsTest {
    @get:Rule val compose = createComposeRule()
    private val api = TradeFakes()
    private val friend = AddFriendViewModel(api)
    private val cardsPicker =
        ProposalCardsViewModel()
    private fun show(content: @Composable () -> Unit) {
        compose.setContent { PokeLedgerTheme { content() } }
        compose.waitForIdle()
    }
    private fun act(action: () -> Unit) {
        compose.runOnIdle(action)
        compose.waitForIdle()
    }

    @Test
    fun publishingANewOfferRemainsReachableInAShortWindow() {
        val inventory = FakeInventoryRepository()
        val chosen = Possession("stock", card(), Finish.HOLO, 3)
        val vm = NewOfferViewModel(inventory, api)
        vm.choose(chosen)
        var published: String? = null
        show {
            Box(Modifier.height(220.dp)) {
                NewOfferRoute(vm, {}, { published = it })
            }
        }
        compose.onNodeWithTag(
            TradeTags.PUBLISH
        ).performScrollTo().assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals("offer", published)
    }

    @Test
    fun profileLoadErrorsOfferRetryWithoutShowingOldInformation() {
        api.profileFailure = ProfileLoadResult.NetworkError
        val vm = ProfileViewModel(api)
        show { ProfileRoute(vm, {}) }
        compose.onNodeWithTag(ProfileTags.RETRY).assertExists()
        for (failure in listOf(ProfileLoadResult.ServerError, ProfileLoadResult.SessionExpired)) {
            act {
                api.profileFailure = failure
                vm.retry()
            }
            assertNull(vm.state.value.profile)
            compose.onNodeWithTag(ProfileTags.RETRY).assertExists()
        }
        act {
            api.profileFailure = null
            vm.retry()
        }
        assertEquals(api.own, vm.state.value.profile)
    }

    @Test
    fun addingAFriendMarksOnlySuccessfulRecipients() {
        val vm = OfferViewModel(api, api)
        show {
            OfferRoute(
                vm,
                friend,
                OfferActions({
                }, {
                }, {
                }),
                cardsPicker
            )
        }
        act {
            vm.open("offer")
            friend.send("other")
        }
        assertEquals(setOf("other"), friend.state.value.sentTo)
        act {
            api.refusal = TradeResult.Failed(RequestFailure.NETWORK)
            friend.send("unknown")
        }
        assertEquals(setOf("other"), friend.state.value.sentTo)
        assertNotNull(friend.state.value.problem)
        assertNull(friend.state.value.busyFor)
    }

    @Test fun listsKeepCriteriaAndRetainLoadedOffersAfterFailure() {
        val vm = TradesViewModel(api, api)
        show { TradesRoute(vm, TradesActions({}, {}, {})) }
        compose.onNodeWithText("Eevee").assertExists()
        act {
            vm.changeQuery(" Eevee ")
            vm.toggleWishlist()
        }
        assertEquals(OfferQuery(name = "Eevee", matchesMyWishlist = true), api.lastQuery)
        act { vm.loadMore() }
        assertEquals(1, vm.state.value.offers.items.size)
        act {
            api.refusal = TradeResult.Failed(RequestFailure.NETWORK)
            vm.open()
        }
        assertEquals(1, vm.state.value.offers.items.size)
        assertNotNull(vm.state.value.offers.problem)
        act {
            api.refusal = null
            vm.select(TradesSection.MINE)
        }
        assertEquals("me", api.lastQuery?.ownerId)
        act {
            vm.loadMore()
            vm.select(TradesSection.PROPOSALS)
        }
        assertEquals(1, vm.state.value.proposals.items.size)
        act {
            vm.changeDirection(Direction.OUTGOING)
            vm.loadMore()
        }
        assertEquals(Direction.OUTGOING, vm.state.value.direction)
        act {
            api.empty = true
            vm.open()
        }
        assertTrue(vm.state.value.proposals.items.isEmpty())
        act { vm.select(TradesSection.MINE) }
        assertTrue(vm.state.value.mine.items.isEmpty())
        act { vm.select(TradesSection.OFFERS) }
        assertTrue(vm.state.value.offers.items.isEmpty())
    }

    @Test fun newOfferRejectsPersonalCardsAndExcessStockBeforePublishing() {
        val inventory = FakeInventoryRepository()
        val owned = Possession("stock", card(), Finish.HOLO, 3)
        val legacy = owned.copy(id = "legacy", card = card(isLocal = true))
        inventory.listResult = InventoryResult.Success(PagedResult(listOf(owned, legacy), 1, 2))
        val vm = NewOfferViewModel(inventory, api)
        var published: String? = null
        show { NewOfferRoute(vm, {}, { published = it }) }
        act {
            vm.loadMore()
            vm.changeQuery("Eevee")
            vm.choose(legacy)
            vm.publish()
        }
        assertTrue(api.calls.isEmpty())
        assertNotNull(vm.state.value.problem)
        act {
            vm.choose(owned)
            vm.changeQuantity("9")
            vm.publish()
        }
        assertTrue(api.calls.isEmpty())
        act {
            vm.changeQuantity("2")
            api.refusal = TradeResult.Failed(RequestFailure.NETWORK)
            vm.publish()
        }
        assertNull(published)
        act {
            api.refusal = null
            vm.publish()
        }
        assertEquals("offer", published)
        assertEquals("publish:stock:2", api.calls.last())
        act {
            vm.choose(null)
            inventory.listResult = InventoryResult.Failed(RequestFailure.NETWORK)
            vm.changeQuery("unknown")
        }
        // The search waits for the typing to pause before asking the server.
        ShadowLooper.idleMainLooper(SEARCH_PAUSE_MILLIS, TimeUnit.MILLISECONDS)
        compose.waitForIdle()
        assertNotNull(vm.state.value.loadFailure)
    }

    @Test fun offerActionsShowServerResultAndNeverClaimSuccessOnRefusal() {
        val vm = OfferViewModel(api, api)
        show {
            OfferRoute(
                vm,
                friend,
                OfferActions({
                }, {
                }, {
                }),
                cardsPicker
            )
        }
        act { vm.open("offer") }
        assertFalse(vm.state.value.isOwn)
        compose.onNodeWithText("Eevee").assertExists()
        act {
            vm.changeQuantity("")
            vm.propose()
        }
        assertNotNull(vm.state.value.actionProblem)
        act {
            vm.changeQuantity("2")
            vm.propose()
        }
        assertEquals(OfferOutcome.PROPOSED, vm.state.value.outcome)
        // The fake server ignores the cards in return, like a server without the extension: the proposal
        // exists, so it is reported as sent without them, never as a failure inviting to send it again.
        act { vm.propose(listOf(ProposalItem("my-copy", 2))) }
        assertEquals(OfferOutcome.PROPOSED_WITHOUT_CARDS, vm.state.value.outcome)
        assertNull(vm.state.value.actionProblem)
        compose.onNodeWithText("Ne la renvoyez pas", substring = true).assertExists()
        act {
            api.currentOffer = api.currentOffer.copy(owner = api.me)
            vm.open("offer")
        }
        assertTrue(vm.state.value.isOwn)
        act {
            vm.changeQuantity("1")
            vm.saveQuantity()
        }
        assertEquals(1, vm.state.value.offer?.quantity)
        act { vm.askWithdraw() }
        assertTrue(vm.state.value.confirmWithdraw)
        act { vm.dismissWithdraw() }
        act {
            api.refusal = TradeResult.Refused(TradeRefusal.REVISION_CONFLICT)
            vm.saveQuantity()
        }
        assertNull(vm.state.value.outcome)
        act {
            api.refusal = null
            vm.open("offer")
            vm.withdraw()
        }
        assertEquals(OfferOutcome.WITHDRAWN, vm.state.value.outcome)
        // The status shown follows the withdrawal (seen "Active" under "Offer withdrawn" on the phone).
        assertEquals(OfferStatus.WITHDRAWN, vm.state.value.offer?.status)
    }

    @Test fun anAcceptedTradeCanBeMarkedCompletedByEitherParticipant() {
        api.currentProposal = api.currentProposal.copy(status = ProposalStatus.ACCEPTED)
        val vm = ProposalViewModel(api, api)
        show { ProposalRoute(vm, friend, {}, {}) }
        act { vm.open("proposal") }
        // The requester too: one confirmation is enough (N3.10).
        assertEquals(listOf(ProposalAction.COMPLETE, ProposalAction.CANCEL), vm.state.value.actions)
        compose.onNodeWithTag(TradeTags.COMPLETE).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(ProposalAction.COMPLETE, vm.state.value.confirm)
        act { vm.perform(ProposalAction.COMPLETE) }
        assertEquals(ProposalStatus.COMPLETED, vm.state.value.proposal?.status)
        assertTrue(vm.state.value.actions.isEmpty())
        assertNull(vm.state.value.contact)
        assertNull(vm.state.value.actionProblem)
    }

    @Test fun aTradeTheOtherParticipantCompletedFirstIsShownDoneWithoutError() {
        api.currentProposal = api.currentProposal.copy(status = ProposalStatus.ACCEPTED)
        val late = object : TradeRepository by api {
            override suspend fun complete(proposal: TradeProposal): TradeResult<TradeProposal> {
                api.currentProposal = proposal.copy(
                    status = ProposalStatus.COMPLETED,
                    revision = proposal.revision + 1
                )
                return TradeResult.Refused(TradeRefusal.REVISION_CONFLICT)
            }
        }
        val vm = ProposalViewModel(late, api)
        show { ProposalRoute(vm, friend, {}, {}) }
        act { vm.open("proposal") }
        act { vm.perform(ProposalAction.COMPLETE) }
        assertEquals(ProposalStatus.COMPLETED, vm.state.value.proposal?.status)
        assertNull(vm.state.value.actionProblem)
    }

    @Test fun acceptedProposalShowsContactAndCancellationRemovesIt() {
        api.currentProposal = api.currentProposal.copy(owner = api.me, requester = api.other)
        val vm = ProposalViewModel(api, api)
        show { ProposalRoute(vm, friend, {}, {}) }
        act { vm.open("proposal") }
        assertEquals(listOf(ProposalAction.ACCEPT, ProposalAction.REJECT), vm.state.value.actions)
        act { vm.ask(ProposalAction.ACCEPT) }
        assertEquals(ProposalAction.ACCEPT, vm.state.value.confirm)
        act {
            vm.dismiss()
            vm.perform(ProposalAction.ACCEPT)
        }
        assertEquals(ProposalStatus.ACCEPTED, vm.state.value.proposal?.status)
        compose.onNodeWithText("Contact autorisé").assertExists()
        act { vm.perform(ProposalAction.CANCEL) }
        assertNull(vm.state.value.contact)
        compose.onNodeWithText("Contact autorisé").assertDoesNotExist()
        act {
            api.currentProposal = api.currentProposal.copy(status = ProposalStatus.PENDING)
            vm.open("proposal")
            vm.perform(ProposalAction.REJECT)
        }
        assertEquals(ProposalStatus.REJECTED, vm.state.value.proposal?.status)
        act {
            api.refusal = TradeResult.Refused(TradeRefusal.NOT_FOUND)
            vm.open("proposal")
        }
        assertNull(vm.state.value.proposal)
        assertNotNull(vm.state.value.loadProblem)
    }

    @Test fun friendshipRequestsAndRemovalAreConfirmedOnlyAfterSuccess() {
        val vm = FriendsViewModel(api)
        show { FriendsRoute(vm, {}, {}) }
        assertEquals(1, vm.state.value.friends.items.size)
        act { vm.send() }
        assertNotNull(vm.state.value.problem)
        act {
            vm.changeRecipient(" other ")
            vm.send()
        }
        assertEquals(FriendOutcome.SENT, vm.state.value.outcome)
        assertEquals("", vm.state.value.recipientId)
        act { vm.accept(api.request) }
        assertEquals(FriendOutcome.ACCEPTED, vm.state.value.outcome)
        act { vm.reject(api.request) }
        assertEquals(FriendOutcome.REJECTED, vm.state.value.outcome)
        act {
            vm.moreFriends()
            vm.moreRequests(Direction.INCOMING)
            vm.moreRequests(Direction.OUTGOING)
        }
        assertEquals(1, vm.state.value.friends.items.size)
        act { vm.askRemove(api.other) }
        assertNotNull(vm.state.value.confirmRemove)
        act {
            vm.askRemove(null)
            vm.remove(api.other)
        }
        assertEquals(FriendOutcome.REMOVED, vm.state.value.outcome)
        act {
            api.refusal = TradeResult.Failed(RequestFailure.NETWORK)
            vm.changeRecipient("other")
            vm.send()
        }
        assertNull(vm.state.value.outcome)
        assertEquals("other", vm.state.value.recipientId)
        act {
            api.refusal = null
            api.empty = true
            vm.open()
        }
        assertTrue(vm.state.value.friends.items.isEmpty())
    }

    @Test fun publicProfileFailureClearsPrivateInformation() {
        val vm = PublicProfileViewModel(api, api)
        show { PublicProfileRoute(vm, {}) }
        act {
            vm.open("other")
            vm.addFriend()
        }
        assertTrue(vm.state.value.requestSent)
        compose.onNodeWithText("Contact privé").assertDoesNotExist()
        act {
            api.publicFailure = PublicProfileResult.NotFound
            vm.open("other")
        }
        assertNull(vm.state.value.profile)
        assertTrue(vm.state.value.missing)
        for (failure in listOf(
            PublicProfileResult.NetworkError,
            PublicProfileResult.ServerError,
            PublicProfileResult.SessionExpired
        )) {
            act {
                api.publicFailure = failure
                vm.open("other")
            }
            assertNotNull(vm.state.value.loadProblem)
        }
    }

    @Test fun profileEditsCanBeCancelledAndSavedWithVisibilityAndContact() {
        val vm = ProfileViewModel(api)
        show { ProfileRoute(vm, {}) }
        assertEquals(api.own, vm.state.value.profile)
        act {
            vm.edit()
            vm.changeContactMessage("nouveau")
            vm.changeVisibility(ProfileVisibility.PUBLIC)
        }
        assertTrue(vm.state.value.isEditing)
        act { vm.cancel() }
        assertEquals("Contact privé", vm.state.value.contactMessage)
        act {
            vm.edit()
            vm.changeContactMessage("  nouveau  ")
            vm.changeVisibility(ProfileVisibility.PUBLIC)
            vm.save()
        }
        assertTrue(vm.state.value.saved)
        assertEquals("nouveau", api.own.contactMessage)
        assertEquals(ProfileVisibility.PUBLIC, api.own.visibility)
        act {
            vm.edit()
            vm.changeContactMessage("x".repeat(501))
            vm.save()
        }
        assertFalse(vm.state.value.fieldErrors.isEmpty())
    }
}
