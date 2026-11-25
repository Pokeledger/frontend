package ca.cstjean.pokeledger.ui.trades

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.profile.ProfileSaveResult
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.profile.PublicProfileResult
import ca.cstjean.pokeledger.domain.trades.Direction
import ca.cstjean.pokeledger.domain.trades.FriendRequest
import ca.cstjean.pokeledger.domain.trades.FriendRequestStatus
import ca.cstjean.pokeledger.domain.trades.OfferQuery
import ca.cstjean.pokeledger.domain.trades.OfferStatus
import ca.cstjean.pokeledger.domain.trades.ProposalItem
import ca.cstjean.pokeledger.domain.trades.ProposalStatus
import ca.cstjean.pokeledger.domain.trades.TradeContact
import ca.cstjean.pokeledger.domain.trades.TradeOffer
import ca.cstjean.pokeledger.domain.trades.TradePage
import ca.cstjean.pokeledger.domain.trades.TradeProposal
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import ca.cstjean.pokeledger.domain.trades.TradeResult
import ca.cstjean.pokeledger.ui.addcard.card

internal class TradeFakes :
    TradeRepository,
    ProfileRepository {
    val me = PublicProfile("me", "Ash", ProfileVisibility.PRIVATE)
    val other = PublicProfile("other", "Misty", ProfileVisibility.PUBLIC)
    var own = OwnProfile(me.id, me.username, me.visibility, "Contact privé", 1)
    var currentOffer = TradeOffer("offer", other, card(), Finish.HOLO, 3, OfferStatus.ACTIVE, 1)
    var currentProposal =
        TradeProposal("proposal", currentOffer.id, me, other, 1, ProposalStatus.PENDING, 1)
    val request = FriendRequest("request", other, me, FriendRequestStatus.PENDING)
    var refusal: TradeResult<Nothing>? = null
    var profileFailure: ProfileLoadResult? = null
    var publicFailure: PublicProfileResult? = null
    var empty = false
    var lastQuery: OfferQuery? = null
    val calls = mutableListOf<String>()
    private fun <T> result(value: T): TradeResult<T> = refusal ?: TradeResult.Success(value)
    private fun <T> page(value: T, page: Int) =
        result(TradePage(if (empty) emptyList() else listOf(value), page, 1, if (empty) 0 else 2))
    override suspend fun load() = profileFailure ?: ProfileLoadResult.Success(own)
    override suspend fun save(draft: ProfileDraft, expectedRevision: Int): ProfileSaveResult {
        own =
            own.copy(
                visibility = draft.visibility,
                contactMessage = draft.contactMessage,
                revision =
                    expectedRevision + 1
            )
        return ProfileSaveResult.Success(own)
    }
    override suspend fun profile(profileId: String) =
        publicFailure ?: PublicProfileResult.Success(other)
    override suspend fun sendFriendRequest(recipientId: String): TradeResult<FriendRequest> {
        calls += "friend:$recipientId"
        return result(request)
    }
    override suspend fun friendRequests(direction: Direction, page: Int) = page(request, page)
    override suspend fun acceptFriendRequest(id: String) =
        result(request.copy(status = FriendRequestStatus.ACCEPTED))
    override suspend fun rejectFriendRequest(id: String) =
        result(request.copy(status = FriendRequestStatus.REJECTED))
    override suspend fun friends(page: Int) = page(other, page)
    override suspend fun removeFriend(profileId: String) = result(profileId)
    override suspend fun publishOffer(itemId: String, quantity: Int): TradeResult<TradeOffer> {
        calls += "publish:$itemId:$quantity"
        return result(currentOffer.copy(owner = me, quantity = quantity))
    }
    override suspend fun changeOffer(offer: TradeOffer, quantity: Int): TradeResult<TradeOffer> {
        if (refusal ==
            null
        ) {
            currentOffer = offer.copy(quantity = quantity, revision = offer.revision + 1)
        }
        return result(currentOffer)
    }
    override suspend fun withdrawOffer(offer: TradeOffer) = result(offer.id)
    override suspend fun offers(query: OfferQuery, page: Int): TradeResult<TradePage<TradeOffer>> {
        lastQuery = query
        return page(currentOffer, page)
    }
    override suspend fun offer(id: String) = result(currentOffer)
    override suspend fun propose(offerId: String, quantity: Int, offeredItems: List<ProposalItem>) =
        result(currentProposal.copy(quantity = quantity))
    override suspend fun proposals(direction: Direction, status: ProposalStatus?, page: Int) =
        page(currentProposal, page)
    override suspend fun proposal(id: String) = result(currentProposal)
    private fun transition(
        proposal: TradeProposal,
        status: ProposalStatus
    ): TradeResult<TradeProposal> {
        if (refusal ==
            null
        ) {
            currentProposal = proposal.copy(status = status, revision = proposal.revision + 1)
        }
        return result(currentProposal)
    }
    override suspend fun accept(proposal: TradeProposal) =
        transition(proposal, ProposalStatus.ACCEPTED)
    override suspend fun reject(proposal: TradeProposal) =
        transition(proposal, ProposalStatus.REJECTED)
    override suspend fun cancel(proposal: TradeProposal) =
        transition(proposal, ProposalStatus.CANCELLED)
    override suspend fun complete(proposal: TradeProposal) =
        transition(proposal, ProposalStatus.COMPLETED)
    override suspend fun contact(proposalId: String) =
        result(listOf(TradeContact(other.id, other.username, "Contact autorisé")))
}
