package ca.cstjean.pokeledger.data.trades

import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.data.profile.toDomain
import ca.cstjean.pokeledger.data.trades.remote.ChangeOfferDto
import ca.cstjean.pokeledger.data.trades.remote.CreateOfferDto
import ca.cstjean.pokeledger.data.trades.remote.CreateProposalDto
import ca.cstjean.pokeledger.data.trades.remote.ExpectedRevisionDto
import ca.cstjean.pokeledger.data.trades.remote.FriendRequestBodyDto
import ca.cstjean.pokeledger.data.trades.remote.FriendRequestDto
import ca.cstjean.pokeledger.data.trades.remote.OfferDto
import ca.cstjean.pokeledger.data.trades.remote.ProposalDto
import ca.cstjean.pokeledger.data.trades.remote.ProposalItemDto
import ca.cstjean.pokeledger.data.trades.remote.TradesApi
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.trades.Direction
import ca.cstjean.pokeledger.domain.trades.FriendRequest
import ca.cstjean.pokeledger.domain.trades.FriendRequestStatus
import ca.cstjean.pokeledger.domain.trades.OfferQuery
import ca.cstjean.pokeledger.domain.trades.OfferStatus
import ca.cstjean.pokeledger.domain.trades.ProposalCard
import ca.cstjean.pokeledger.domain.trades.ProposalItem
import ca.cstjean.pokeledger.domain.trades.ProposalStatus
import ca.cstjean.pokeledger.domain.trades.TradeContact
import ca.cstjean.pokeledger.domain.trades.TradeOffer
import ca.cstjean.pokeledger.domain.trades.TradePage
import ca.cstjean.pokeledger.domain.trades.TradeProposal
import ca.cstjean.pokeledger.domain.trades.TradeRefusal
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import ca.cstjean.pokeledger.domain.trades.TradeResult
import javax.inject.Inject
import retrofit2.Response

/**
 * Sorts the answers of [TradesApi] the same way for the real and the simulated server. A body the app cannot
 * read (unknown status, finish or visibility) is a server error: nothing is guessed.
 */
@Suppress("TooManyFunctions") // One function per route of the contract.
class TradeRepositoryImpl @Inject constructor(
    private val api: TradesApi,
    private val caller: ApiCaller
) : TradeRepository {
    override suspend fun sendFriendRequest(recipientId: String) =
        call({ api.sendFriendRequest(FriendRequestBodyDto(recipientId)) }) { it.toDomain() }

    override suspend fun friendRequests(direction: Direction, page: Int) =
        call({ api.friendRequests(direction.apiValue, page, PAGE_SIZE) }) { body ->
            body.items.map { it.toDomain() }.allOrNull()
                ?.let { TradePage(it, body.page, body.pageSize, body.total) }
        }

    override suspend fun acceptFriendRequest(id: String) =
        call({ api.acceptFriendRequest(id) }) { it.toDomain() }

    override suspend fun rejectFriendRequest(id: String) =
        call({ api.rejectFriendRequest(id) }) { it.toDomain() }

    override suspend fun friends(page: Int) = call({ api.friends(page, PAGE_SIZE) }) { body ->
        body.items.map { it.toDomain() }.allOrNull()
            ?.let { TradePage(it, body.page, body.pageSize, body.total) }
    }

    override suspend fun removeFriend(profileId: String) =
        call({ api.removeFriend(profileId) }) { it.id }

    override suspend fun publishOffer(itemId: String, quantity: Int) =
        call({ api.createOffer(CreateOfferDto(itemId, quantity)) }) { it.toDomain() }

    override suspend fun changeOffer(offer: TradeOffer, quantity: Int) = call({
        api.changeOffer(offer.id, ChangeOfferDto(quantity, offer.revision))
    }) { it.toDomain() }

    override suspend fun withdrawOffer(offer: TradeOffer) =
        call({ api.withdrawOffer(offer.id, offer.revision) }) { it.id }

    override suspend fun offers(query: OfferQuery, page: Int) = call({
        api.offers(
            page = page,
            pageSize = PAGE_SIZE,
            cardId = query.cardId?.ifBlank { null },
            setId = query.setId?.ifBlank { null },
            name = query.name?.trim()?.ifEmpty { null },
            rarity = query.rarity?.ifBlank { null },
            finish = query.finish?.apiValue,
            nationalPokedexNumber = query.nationalPokedexNumber,
            ownerId = query.ownerId?.ifBlank { null },
            // Android omits an inactive filter (C0).
            matchesMyWishlist = query.matchesMyWishlist.takeIf { it }
        )
    }) { body ->
        body.items.map { it.toDomain() }.allOrNull()
            ?.let { TradePage(it, body.page, body.pageSize, body.total) }
    }

    override suspend fun offer(id: String) = call({ api.offer(id) }) { it.toDomain() }

    override suspend fun propose(offerId: String, quantity: Int, offeredItems: List<ProposalItem>) =
        call({
            api.createProposal(
                CreateProposalDto(
                    offerId,
                    quantity,
                    offeredItems.map {
                        ProposalItemDto(it.itemId, it.quantity)
                    }
                )
            )
        }) { body ->
            // An older server must not silently turn a two-sided proposal into a plain request.
            body.takeIf {
                offeredItems.map { it.quantity }.sorted() ==
                    body.offeredCards.map { it.quantity }.sorted()
            }?.toDomain()
        }

    override suspend fun proposals(direction: Direction, status: ProposalStatus?, page: Int) =
        call({ api.proposals(direction.apiValue, page, PAGE_SIZE, status?.apiValue) }) { body ->
            body.items.map { it.toDomain() }.allOrNull()
                ?.let { TradePage(it, body.page, body.pageSize, body.total) }
        }

    override suspend fun proposal(id: String) = call({ api.proposal(id) }) { it.toDomain() }

    override suspend fun accept(proposal: TradeProposal) = transition(proposal, "accept")

    override suspend fun reject(proposal: TradeProposal) = transition(proposal, "reject")

    override suspend fun cancel(proposal: TradeProposal) = transition(proposal, "cancel")

    override suspend fun contact(proposalId: String) = call({ api.contact(proposalId) }) { body ->
        body.participants.map { TradeContact(it.profileId, it.username, it.contactMessage) }
    }

    private suspend fun transition(proposal: TradeProposal, action: String) = call({
        api.transition(proposal.id, action, ExpectedRevisionDto(proposal.revision))
    }) { it.toDomain() }

    private suspend fun <D, T> call(
        request: suspend () -> Response<D>,
        map: (D) -> T?
    ): TradeResult<T> = when (val outcome = caller.execute(request)) {
        is ApiOutcome.Success -> map(outcome.body)?.let { TradeResult.Success(it) }
            ?: TradeResult.Failed(RequestFailure.SERVER)

        is ApiOutcome.Rejected -> outcome.error.refusal()
            ?.let { TradeResult.Refused(it) }
            ?: TradeResult.Failed(RequestFailure.SERVER)

        is ApiOutcome.Failed -> TradeResult.Failed(outcome.failure)
    }

    private companion object {
        /** C0: default 20, at most 100. */
        const val PAGE_SIZE = 20
    }
}

/** 403 is sorted by the code alone: ApiCaller treats it as a server failure otherwise. */
internal fun ApiErrorDto.refusal(): TradeRefusal? = when {
    statusCode == HTTP_NOT_FOUND -> TradeRefusal.NOT_FOUND
    code == "VALIDATION_FAILED" -> TradeRefusal.INVALID
    code == "FRIEND_REQUEST_ALREADY_EXISTS" -> TradeRefusal.ALREADY_EXISTS
    code == "OFFER_UNAVAILABLE" -> TradeRefusal.OFFER_UNAVAILABLE
    code == "REVISION_CONFLICT" -> TradeRefusal.REVISION_CONFLICT
    code == "INVALID_TRANSITION" -> TradeRefusal.INVALID_TRANSITION
    code == "CONTACT_NOT_AVAILABLE" -> TradeRefusal.CONTACT_NOT_AVAILABLE
    else -> null
}

private const val HTTP_NOT_FOUND = 404

private fun <T> List<T?>.allOrNull(): List<T>? = if (any { it == null }) null else filterNotNull()

private fun FriendRequestDto.toDomain(): FriendRequest? {
    val from = sender.toDomain()
    val to = recipient.toDomain()
    val state = FriendRequestStatus.fromApi(status)
    return if (from == null || to == null ||
        state == null
    ) {
        null
    } else {
        FriendRequest(id, from, to, state)
    }
}

private fun OfferDto.toDomain(): TradeOffer? {
    val profile: PublicProfile? = owner.toDomain()
    val finishValue = Finish.fromApi(offeredCard.finish)
    val state = OfferStatus.fromApi(status)
    return if (profile == null || finishValue == null || state == null) {
        null
    } else {
        TradeOffer(id, profile, offeredCard.card.toDomain(), finishValue, quantity, state, revision)
    }
}

@Suppress("ReturnCount") // Invalid participants, finishes or quantities cannot form a proposal.
private fun ProposalDto.toDomain(): TradeProposal? {
    val from = requester.toDomain()
    val to = owner.toDomain()
    val state = ProposalStatus.fromApi(status)
    return if (from == null || to == null || state == null) {
        null
    } else {
        val cards = offeredCards.map { offered ->
            val finish = Finish.fromApi(offered.finish) ?: return null
            if (offered.quantity < 1) return null
            ProposalCard(offered.card.toDomain(), finish, offered.quantity)
        }
        TradeProposal(id, offerId, from, to, quantity, state, revision, cards)
    }
}
