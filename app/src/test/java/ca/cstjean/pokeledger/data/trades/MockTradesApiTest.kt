package ca.cstjean.pokeledger.data.trades

import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.MockSocialSeed
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.profile.ProfileRepositoryImpl
import ca.cstjean.pokeledger.data.profile.mock.MockProfileApi
import ca.cstjean.pokeledger.data.trades.mock.MockTradesApi
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import ca.cstjean.pokeledger.domain.trades.Direction
import ca.cstjean.pokeledger.domain.trades.OfferQuery
import ca.cstjean.pokeledger.domain.trades.ProposalStatus
import ca.cstjean.pokeledger.domain.trades.TradeOffer
import ca.cstjean.pokeledger.domain.trades.TradeProposal
import ca.cstjean.pokeledger.domain.trades.TradeRefusal
import ca.cstjean.pokeledger.domain.trades.TradeResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The simulated N3.3–N3.9 routes, through the real repository (docs/api/trades-contract.md). */
class MockTradesApiTest {
    private val testServer = TestServer()
    private val caller = ApiCaller(testServer.json)
    private val trades =
        TradeRepositoryImpl(
            MockTradesApi(testServer.json, testServer.server, latencyMillis = 0),
            caller
        )
    private val profiles =
        ProfileRepositoryImpl(MockProfileApi(testServer.json, testServer.server, 0), caller)

    private fun <T> TradeResult<T>.value(): T = (this as TradeResult.Success).value

    private suspend fun offerIds() = trades.offers(OfferQuery(), 1).value().items.map { it.id }

    @Test
    fun aPrivateOwnerShowsItsOffersToFriendsOnly() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        // Ondine and Régis are public; Pierre is private and a friend of Ash.
        assertEquals(
            listOf("seed-offer-4", "seed-offer-3", "seed-offer-2", "seed-offer-1"),
            offerIds()
        )

        testServer.signIn(MockSocialSeed.ONDINE_ID)
        assertEquals(listOf("seed-offer-4", "seed-offer-2", "seed-offer-1"), offerIds())
    }

    @Test
    fun theWishlistFilterKeepsTheCardsOfMyGoals() = runTest {
        testServer.signIn(MockSeed.ASH_ID)

        val offers = trades.offers(OfferQuery(matchesMyWishlist = true, name = "on"), 1).value()

        // Umbreon (sv8pt5-60) and Sylveon (sv8pt5-40) are targets of « Famille Évoli »; the filters combine.
        assertEquals(setOf("sv8pt5-60", "sv8pt5-40"), offers.items.map { it.card.id }.toSet())
        assertEquals(2, offers.total)

        // An account without goals has no wishlist: nothing matches.
        testServer.signIn(MockSocialSeed.ONDINE_ID)
        assertEquals(0, trades.offers(OfferQuery(matchesMyWishlist = true), 1).value().total)
    }

    @Test
    fun anOfferIsLimitedToTheStock_andNeverAPersonalCard() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        // seed-possession-2 is Pikachu normal ×3.
        assertEquals(
            TradeResult.Refused(TradeRefusal.OFFER_UNAVAILABLE),
            trades.publishOffer("seed-possession-2", 4)
        )
        assertEquals(TradeResult.Refused(TradeRefusal.NOT_FOUND), trades.publishOffer("unknown", 1))

        val offer = trades.publishOffer("seed-possession-2", 3).value()
        assertEquals(3, offer.quantity)
        assertEquals(MockSeed.ASH_ID, offer.owner.id)

        val changed = trades.changeOffer(offer, 2).value()
        assertEquals(
            TradeResult.Refused(TradeRefusal.REVISION_CONFLICT),
            trades.changeOffer(offer, 1)
        )
        assertEquals(changed.id, trades.withdrawOffer(changed).value())
        assertTrue(
            offer.id !in
                trades.offers(OfferQuery(ownerId = MockSeed.ASH_ID), 1).value().items.map { it.id }
        )
    }

    @Test
    fun aProposalGivesTheContactOnceAccepted_andLosesItWhenCancelled() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        val offer: TradeOffer = trades.offer("seed-offer-1").value()
        assertEquals(
            TradeResult.Refused(TradeRefusal.OFFER_UNAVAILABLE),
            trades.propose(offer.id, 2)
        )
        val proposal: TradeProposal = trades.propose(offer.id, 1).value()
        assertEquals(
            TradeResult.Refused(TradeRefusal.CONTACT_NOT_AVAILABLE),
            trades.contact(proposal.id)
        )
        // The requester cannot accept.
        assertEquals(TradeResult.Refused(TradeRefusal.INVALID_TRANSITION), trades.accept(proposal))

        testServer.signIn(MockSocialSeed.ONDINE_ID)
        val received = trades.proposals(Direction.INCOMING, null, 1).value().items.single()
        val accepted = trades.accept(received).value()
        assertEquals(ProposalStatus.ACCEPTED, accepted.status)
        val contact = trades.contact(proposal.id).value()
        assertEquals(setOf("Ash_Ketchum", "Ondine"), contact.map { it.username }.toSet())
        assertTrue(
            contact.single {
                it.username == "Ondine"
            }.contactMessage!!.startsWith("Discord")
        )

        testServer.signIn(MockSeed.ASH_ID)
        val cancelled = trades.cancel(trades.proposal(proposal.id).value()).value()
        assertEquals(ProposalStatus.CANCELLED, cancelled.status)
        assertEquals(
            TradeResult.Refused(TradeRefusal.CONTACT_NOT_AVAILABLE),
            trades.contact(proposal.id)
        )
    }

    @Test
    fun aProposalIsSeenByItsParticipantsOnly() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        val proposal = trades.propose("seed-offer-4", 1).value()

        testServer.signIn(MockSocialSeed.ONDINE_ID)
        assertEquals(TradeResult.Refused(TradeRefusal.NOT_FOUND), trades.proposal(proposal.id))
        assertEquals(TradeResult.Refused(TradeRefusal.NOT_FOUND), trades.contact(proposal.id))
    }

    @Test
    fun friendRequests_acceptRefuseAndRemove() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        val incoming = trades.friendRequests(Direction.INCOMING, 1).value().items.single()
        assertEquals(MockSocialSeed.REGIS_ID, incoming.sender.id)
        trades.acceptFriendRequest(incoming.id).value()
        assertEquals(
            setOf("Pierre", "Regis_Chen"),
            trades.friends(1).value().items.map { it.username }.toSet()
        )

        assertEquals(
            TradeResult.Refused(TradeRefusal.INVALID),
            trades.sendFriendRequest(MockSeed.ASH_ID)
        )
        assertEquals(
            TradeResult.Refused(TradeRefusal.NOT_FOUND),
            trades.sendFriendRequest("nobody")
        )
        trades.sendFriendRequest(MockSocialSeed.ONDINE_ID).value()
        assertEquals(
            TradeResult.Refused(TradeRefusal.ALREADY_EXISTS),
            trades.sendFriendRequest(MockSocialSeed.ONDINE_ID)
        )

        // Without the friendship, Pierre's private offer is no longer visible.
        assertEquals(
            MockSocialSeed.PIERRE_ID,
            trades.removeFriend(MockSocialSeed.PIERRE_ID).value()
        )
        assertTrue("seed-offer-3" !in offerIds())
    }

    @Test
    fun becomingPublicShowsMyOffersToEveryone() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        val offer = trades.publishOffer("seed-possession-1", 1).value()
        testServer.signIn(MockSocialSeed.ONDINE_ID)
        assertTrue(offer.id !in offerIds())

        testServer.signIn(MockSeed.ASH_ID)
        profiles.save(ProfileDraft(ProfileVisibility.PUBLIC, ""), 0)
        testServer.signIn(MockSocialSeed.ONDINE_ID)
        assertTrue(offer.id in offerIds())
    }

    @Test
    fun cardsInReturn_arePrivateSnapshots_checkedAgainAtAcceptance_withoutMovingStock() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        val item = ca.cstjean.pokeledger.domain.trades.ProposalItem("seed-possession-2", 2)
        val proposal = trades.propose("seed-offer-1", 1, listOf(item)).value()
        assertEquals(2, proposal.offeredCards.single().quantity)
        assertEquals("Pikachu", proposal.offeredCards.single().card.name)
        testServer.server.asUser { data ->
            assertEquals(3, data.possessions.single { it.id == item.itemId }.quantity)
            data.possessions.replaceAll { if (it.id == item.itemId) it.copy(quantity = 1) else it }
        }
        testServer.signIn(MockSocialSeed.ONDINE_ID)
        assertEquals(2, trades.proposal(proposal.id).value().offeredCards.single().quantity)
        assertEquals(TradeResult.Refused(TradeRefusal.OFFER_UNAVAILABLE), trades.accept(proposal))
        testServer.signIn(MockSocialSeed.REGIS_ID)
        assertEquals(TradeResult.Refused(TradeRefusal.NOT_FOUND), trades.proposal(proposal.id))
    }

    @Test
    fun invalidOrForeignCardsInReturn_areRefused() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        val item = ca.cstjean.pokeledger.domain.trades.ProposalItem("seed-possession-2", 1)
        assertEquals(
            TradeResult.Refused(TradeRefusal.INVALID),
            trades.propose("seed-offer-1", 1, listOf(item, item))
        )
        assertEquals(
            TradeResult.Refused(TradeRefusal.INVALID),
            trades.propose("seed-offer-1", 1, listOf(item.copy(quantity = 0)))
        )
        assertEquals(
            TradeResult.Refused(TradeRefusal.OFFER_UNAVAILABLE),
            trades.propose("seed-offer-1", 1, listOf(item.copy(itemId = "foreign")))
        )
        val legacy = testServer.legacyCard("Legacy trade")
        assertEquals(
            TradeResult.Refused(TradeRefusal.OFFER_UNAVAILABLE),
            trades.propose("seed-offer-1", 1, listOf(item.copy(itemId = legacy.id)))
        )
        val proposal = trades.propose("seed-offer-1", 1, listOf(item)).value()
        testServer.signIn(MockSocialSeed.ONDINE_ID)
        assertEquals(ProposalStatus.ACCEPTED, trades.accept(proposal).value().status)
    }
}
