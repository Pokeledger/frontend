package ca.cstjean.pokeledger.data.trades.mock

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.common.mock.MockIdentity
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockSocialState
import ca.cstjean.pokeledger.data.common.mock.MockState
import ca.cstjean.pokeledger.data.common.mock.StoredFriendRequest
import ca.cstjean.pokeledger.data.common.mock.StoredOffer
import ca.cstjean.pokeledger.data.common.mock.StoredProfile
import ca.cstjean.pokeledger.data.common.mock.StoredProposal
import ca.cstjean.pokeledger.data.common.mock.StoredProposalItem
import ca.cstjean.pokeledger.data.common.mock.nextSocialId
import ca.cstjean.pokeledger.data.common.mock.socialIdentity
import ca.cstjean.pokeledger.data.common.mock.userKey
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi.Companion.cardOf
import ca.cstjean.pokeledger.data.profile.remote.PublicProfileDto
import ca.cstjean.pokeledger.data.trades.remote.ChangeOfferDto
import ca.cstjean.pokeledger.data.trades.remote.ContactDto
import ca.cstjean.pokeledger.data.trades.remote.ContactParticipantDto
import ca.cstjean.pokeledger.data.trades.remote.CreateOfferDto
import ca.cstjean.pokeledger.data.trades.remote.CreateProposalDto
import ca.cstjean.pokeledger.data.trades.remote.DeletedDto
import ca.cstjean.pokeledger.data.trades.remote.ExpectedRevisionDto
import ca.cstjean.pokeledger.data.trades.remote.FriendRequestBodyDto
import ca.cstjean.pokeledger.data.trades.remote.FriendRequestDto
import ca.cstjean.pokeledger.data.trades.remote.FriendRequestPageDto
import ca.cstjean.pokeledger.data.trades.remote.OfferDto
import ca.cstjean.pokeledger.data.trades.remote.OfferPageDto
import ca.cstjean.pokeledger.data.trades.remote.OfferedCardDto
import ca.cstjean.pokeledger.data.trades.remote.ProfilePageDto
import ca.cstjean.pokeledger.data.trades.remote.ProposalCardDto
import ca.cstjean.pokeledger.data.trades.remote.ProposalDto
import ca.cstjean.pokeledger.data.trades.remote.ProposalPageDto
import ca.cstjean.pokeledger.data.trades.remote.TradesApi
import java.net.HttpURLConnection.HTTP_CREATED
import java.net.HttpURLConnection.HTTP_OK
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Simulated friends and trades of Core (N3.3–N3.9, docs/api/trades-contract.md), shared by every account of the
 * [MockServer]. Rules chosen by the PO: a private profile and its offers are seen by its friends only; every copy
 * may be offered, personal cards never; an accepted proposal may still be cancelled by either participant, which
 * withdraws the contact. No stock is ever changed by a trade.
 *
 * [syncInventory] copies the real inventory into the mock first when the inventory is on Core, so an offer is
 * checked against the real stock.
 */
@Suppress("TooManyFunctions", "LargeClass") // One function per route of the contract.
class MockTradesApi(
    json: Json,
    private val server: MockServer,
    private val latencyMillis: Long,
    private val syncInventory: suspend () -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis
) : TradesApi {
    @Inject
    constructor(json: Json, server: MockServer) : this(json, server, DEFAULT_LATENCY_MILLIS)

    /** The same API that first reads the real inventory (inventory on Core, trades simulated). */
    fun withInventory(sync: suspend () -> Unit) =
        MockTradesApi(responses.json, server, latencyMillis, sync, clock)

    private val responses = Responses(json)

    // Friends --------------------------------------------------------------------------------------------

    override suspend fun sendFriendRequest(body: FriendRequestBodyDto) = answer { state, me ->
        val social = state.social
        val recipient = social.profile(body.recipientId.trim())
        when {
            body.recipientId.isBlank() -> responses.invalid("recipientId", "REQUIRED")

            body.recipientId.trim() == me.id -> responses.invalid("recipientId", "SELF")

            recipient == null -> responses.notFound("PROFILE_NOT_FOUND")

            social.areFriends(me.id, recipient.id) || social.friendRequests.any {
                it.status == PENDING &&
                    setOf(it.senderId, it.recipientId) == setOf(me.id, recipient.id)
            } -> responses.conflict("FRIEND_REQUEST_ALREADY_EXISTS")

            else -> {
                val request = StoredFriendRequest(
                    id = state.nextSocialId("friend-request"),
                    senderId = me.id,
                    recipientId = recipient.id,
                    createdAtMillis = clock()
                )
                social.friendRequests += request
                Response.success(HTTP_CREATED, request.toDto(social))
            }
        }
    }

    override suspend fun friendRequests(direction: String, page: Int, pageSize: Int) =
        answer { state, me ->
            val incoming = when (direction) {
                INCOMING -> true
                OUTGOING -> false
                else -> return@answer responses.invalidQuery("direction")
            }
            paged(page, pageSize) { from, size ->
                val all = state.social.friendRequests
                    .filter { it.status == PENDING }
                    .filter { if (incoming) it.recipientId == me.id else it.senderId == me.id }
                    .sortedWith(
                        compareByDescending<StoredFriendRequest> {
                            it.createdAtMillis
                        }.thenByDescending { it.id }
                    )
                FriendRequestPageDto(
                    all.drop(from).take(size).map { it.toDto(state.social) },
                    page,
                    size,
                    all.size
                )
            }
        }

    override suspend fun acceptFriendRequest(id: String) = answerRequest(id, ACCEPTED)

    override suspend fun rejectFriendRequest(id: String) = answerRequest(id, REJECTED)

    private suspend fun answerRequest(id: String, status: String) = answer { state, me ->
        val request = state.social.friendRequests.firstOrNull {
            it.id == id &&
                it.recipientId == me.id
        }
        when {
            request == null -> responses.notFound("FRIEND_REQUEST_NOT_FOUND")

            request.status != PENDING -> responses.conflict("INVALID_TRANSITION")

            else -> {
                val answered = request.copy(status = status)
                state.social.friendRequests.replaceAll { if (it.id == id) answered else it }
                Response.success(HTTP_OK, answered.toDto(state.social))
            }
        }
    }

    override suspend fun friends(page: Int, pageSize: Int) = answer { state, me ->
        paged(page, pageSize) { from, size ->
            val all = state.social.friendRequests
                .filter { it.status == ACCEPTED && me.id in setOf(it.senderId, it.recipientId) }
                .mapNotNull {
                    state.social.profile(
                        if (it.senderId ==
                            me.id
                        ) {
                            it.recipientId
                        } else {
                            it.senderId
                        }
                    )
                }
                .distinctBy { it.id }
                .sortedWith(compareBy<StoredProfile> { it.username.lowercase() }.thenBy { it.id })
            ProfilePageDto(all.drop(from).take(size).map { it.toPublic() }, page, size, all.size)
        }
    }

    override suspend fun removeFriend(profileId: String) = answer { state, me ->
        if (!state.social.areFriends(me.id, profileId)) {
            responses.notFound("FRIEND_NOT_FOUND")
        } else {
            state.social.friendRequests.removeAll {
                it.status == ACCEPTED &&
                    setOf(it.senderId, it.recipientId) == setOf(me.id, profileId)
            }
            Response.success(HTTP_OK, DeletedDto(profileId))
        }
    }

    // Offers ---------------------------------------------------------------------------------------------

    override suspend fun createOffer(body: CreateOfferDto) = answer(sync = true) { state, me ->
        val stock = state.stockOf(body.itemId)
        when {
            body.quantity < 1 -> responses.invalid("quantity", "NOT_POSITIVE")

            stock == null -> responses.notFound("ITEM_NOT_FOUND")

            stock.card.isLocal -> responses.invalid("itemId", "LOCAL_CARD_NOT_ALLOWED")

            body.quantity > stock.quantity -> responses.conflict("OFFER_UNAVAILABLE")

            else -> {
                val offer = StoredOffer(
                    id = state.nextSocialId("offer"),
                    ownerId = me.id,
                    possessionId = body.itemId,
                    card = stock.card,
                    finish = stock.finish,
                    quantity = body.quantity,
                    createdAtMillis = clock()
                )
                state.social.offers += offer
                Response.success(HTTP_CREATED, offer.toDto(state.social))
            }
        }
    }

    override suspend fun changeOffer(offerId: String, body: ChangeOfferDto) =
        answer(sync = true) { state, me ->
            val offer = state.social.offers.firstOrNull { it.id == offerId && it.ownerId == me.id }
            val stock = offer?.let { state.stockOf(it.possessionId) }
            when {
                offer == null -> responses.notFound("OFFER_NOT_FOUND")

                body.quantity < 1 -> responses.invalid("quantity", "NOT_POSITIVE")

                body.expectedRevision != offer.revision -> responses.conflict("REVISION_CONFLICT")

                offer.status != ACTIVE || stock == null || body.quantity > stock.quantity ->
                    responses.conflict("OFFER_UNAVAILABLE")

                else -> {
                    val changed = offer.copy(
                        quantity = body.quantity,
                        revision = offer.revision + 1
                    )
                    state.social.offers.replaceAll { if (it.id == offerId) changed else it }
                    Response.success(HTTP_OK, changed.toDto(state.social))
                }
            }
        }

    override suspend fun withdrawOffer(offerId: String, expectedRevision: Int) = answer {
            state,
            me
        ->
        val offer = state.social.offers.firstOrNull { it.id == offerId && it.ownerId == me.id }
        when {
            offer == null || offer.status == WITHDRAWN -> responses.notFound("OFFER_NOT_FOUND")

            expectedRevision != offer.revision -> responses.conflict("REVISION_CONFLICT")

            else -> {
                val withdrawn = offer.copy(status = WITHDRAWN, revision = offer.revision + 1)
                state.social.offers.replaceAll { if (it.id == offerId) withdrawn else it }
                Response.success(HTTP_OK, DeletedDto(offerId))
            }
        }
    }

    // The filters of the route, combined by AND.
    @Suppress("LongParameterList", "CyclomaticComplexMethod")
    override suspend fun offers(
        page: Int,
        pageSize: Int,
        cardId: String?,
        setId: String?,
        name: String?,
        rarity: String?,
        finish: String?,
        nationalPokedexNumber: Int?,
        ownerId: String?,
        matchesMyWishlist: Boolean?
    ) = answer { state, me ->
        if (finish != null && finish !in FINISHES) return@answer responses.invalidQuery("finish")
        if (nationalPokedexNumber != null && nationalPokedexNumber < 1) {
            return@answer responses.invalidQuery("nationalPokedexNumber")
        }
        val wanted = if (matchesMyWishlist == true) {
            state.userKey(server.currentIdentity())
                ?.let { key ->
                    state.dataOf(key).goals.flatMap { it.targets }.map { it.cardId }.toSet()
                }
                .orEmpty()
        } else {
            null
        }
        paged(page, pageSize) { from, size ->
            val all = state.social.offers
                .filter { it.status == ACTIVE && state.social.canSee(me.id, it.ownerId) }
                .filter { cardId == null || it.card.id == cardId }
                .filter { setId == null || it.card.setId.equals(setId, ignoreCase = true) }
                .filter { name == null || it.card.name.contains(name, ignoreCase = true) }
                .filter { rarity == null || it.card.rarity.equals(rarity, ignoreCase = true) }
                .filter { finish == null || it.finish == finish }
                .filter {
                    nationalPokedexNumber == null ||
                        nationalPokedexNumber in it.card.nationalPokedexNumbers
                }
                .filter { ownerId == null || it.ownerId == ownerId }
                .filter { wanted == null || it.card.id in wanted }
                .sortedWith(
                    compareByDescending<StoredOffer> {
                        it.createdAtMillis
                    }.thenByDescending { it.id }
                )
            OfferPageDto(
                all.drop(from).take(size).map {
                    it.toDto(state.social)
                },
                page,
                size,
                all.size
            )
        }
    }

    override suspend fun offer(offerId: String) = answer { state, me ->
        val offer = state.social.offers.firstOrNull { it.id == offerId }
        if (offer == null || !state.social.canSee(me.id, offer.ownerId)) {
            responses.notFound("OFFER_NOT_FOUND")
        } else {
            Response.success(HTTP_OK, offer.toDto(state.social))
        }
    }

    // Proposals ------------------------------------------------------------------------------------------

    override suspend fun createProposal(body: CreateProposalDto) =
        answer(sync = body.offeredItems.isNotEmpty()) {
                state,
                me
            ->
            val offer = state.social.offers.firstOrNull { it.id == body.offerId }
                ?.takeIf { state.social.canSee(me.id, it.ownerId) }
            when {
                body.quantity < 1 -> responses.invalid("quantity", "NOT_POSITIVE")

                body.offeredItems.any { it.quantity < 1 } ||
                    body.offeredItems.map { it.itemId }.distinct().size != body.offeredItems.size ->
                    responses.invalid("offeredItems", "INVALID")

                body.offeredItems.any { item ->
                    val stock = state.stockOf(item.itemId)
                    stock == null || stock.card.isLocal || item.quantity > stock.quantity
                } -> responses.conflict("OFFER_UNAVAILABLE")

                offer == null -> responses.notFound("OFFER_NOT_FOUND")

                offer.ownerId == me.id -> responses.invalid("offerId", "OWN_OFFER")

                offer.status != ACTIVE || body.quantity > offer.quantity ->
                    responses.conflict("OFFER_UNAVAILABLE")

                else -> {
                    val proposal = StoredProposal(
                        id = state.nextSocialId("proposal"),
                        offerId = offer.id,
                        requesterId = me.id,
                        ownerId = offer.ownerId,
                        quantity = body.quantity,
                        createdAtMillis = clock(),
                        requesterUserKey = state.userKey(server.currentIdentity()),
                        offeredItems = body.offeredItems.map { item ->
                            val stock = checkNotNull(state.stockOf(item.itemId))
                            StoredProposalItem(item.itemId, stock.card, stock.finish, item.quantity)
                        }
                    )
                    state.social.proposals += proposal
                    Response.success(HTTP_CREATED, proposal.toDto(state.social))
                }
            }
        }

    override suspend fun proposals(direction: String, page: Int, pageSize: Int, status: String?) =
        answer { state, me ->
            val incoming = when (direction) {
                INCOMING -> true
                OUTGOING -> false
                else -> return@answer responses.invalidQuery("direction")
            }
            if (status != null && status !in PROPOSAL_STATUSES) {
                return@answer responses.invalidQuery("status")
            }
            paged(page, pageSize) { from, size ->
                val all = state.social.proposals
                    .filter { if (incoming) it.ownerId == me.id else it.requesterId == me.id }
                    .filter { status == null || it.status == status }
                    .sortedWith(
                        compareByDescending<StoredProposal> {
                            it.createdAtMillis
                        }.thenByDescending { it.id }
                    )
                ProposalPageDto(
                    all.drop(from).take(size).map {
                        it.toDto(state.social)
                    },
                    page,
                    size,
                    all.size
                )
            }
        }

    override suspend fun proposal(proposalId: String) = answer { state, me ->
        state.participating(me, proposalId)
            ?.let { Response.success(HTTP_OK, it.toDto(state.social)) }
            ?: responses.notFound("PROPOSAL_NOT_FOUND")
    }

    @Suppress("CyclomaticComplexMethod") // The transitions allowed, one per line.
    override suspend fun transition(proposalId: String, action: String, body: ExpectedRevisionDto) =
        answer(sync = action == ACCEPT) { state, me ->
            val proposal = state.participating(me, proposalId)
                ?: return@answer responses.notFound("PROPOSAL_NOT_FOUND")
            if (action !in
                setOf(ACCEPT, REJECT, CANCEL)
            ) {
                return@answer responses.notFound("ROUTE_NOT_FOUND")
            }
            if (body.expectedRevision !=
                proposal.revision
            ) {
                return@answer responses.conflict("REVISION_CONFLICT")
            }
            val isOwner = proposal.ownerId == me.id
            val next = when {
                action == ACCEPT && isOwner && proposal.status == PENDING -> ACCEPTED
                action == REJECT && isOwner && proposal.status == PENDING -> REJECTED
                action == CANCEL && !isOwner && proposal.status == PENDING -> CANCELLED
                action == CANCEL && proposal.status == ACCEPTED -> CANCELLED
                else -> return@answer responses.conflict("INVALID_TRANSITION")
            }
            if (next == ACCEPTED && !state.stillOffered(proposal)) {
                return@answer responses.conflict("OFFER_UNAVAILABLE")
            }
            val changed = proposal.copy(status = next, revision = proposal.revision + 1)
            state.social.proposals.replaceAll { if (it.id == proposalId) changed else it }
            Response.success(HTTP_OK, changed.toDto(state.social))
        }

    override suspend fun contact(proposalId: String) = answer { state, me ->
        val proposal = state.participating(me, proposalId)
        when {
            proposal == null -> responses.notFound("PROPOSAL_NOT_FOUND")

            proposal.status != ACCEPTED -> responses.error(HTTP_FORBIDDEN, "CONTACT_NOT_AVAILABLE")

            else -> Response.success(
                HTTP_OK,
                ContactDto(
                    listOf(proposal.requesterId, proposal.ownerId).mapNotNull { id ->
                        state.social.profile(id)?.let {
                            ContactParticipantDto(it.id, it.username, it.contactMessage)
                        }
                    }
                )
            )
        }
    }

    // Helpers --------------------------------------------------------------------------------------------

    private data class Stock(val card: CatalogCardDto, val finish: String, val quantity: Int)

    /** A possession of the signed-in account with its card, or null when it has none with this id. */
    private fun MockState.stockOf(itemId: String): Stock? {
        val data = userKey(server.currentIdentity())?.let(::dataOf)
        val stored = data?.possessions?.firstOrNull { it.id == itemId }
        val card = stored?.let { data.cardOf(it.cardId) }
        return if (stored == null ||
            card == null
        ) {
            null
        } else {
            Stock(card, stored.finish, stored.quantity)
        }
    }

    /** The offer is still active and its owner (the signed-in account) still has the copies. */
    private fun MockState.stillOffered(proposal: StoredProposal): Boolean {
        val offer = social.offers.firstOrNull { it.id == proposal.offerId }
        val stock = offer?.let { stockOf(it.possessionId) }
        return offer != null && stock != null && offer.status == ACTIVE &&
            proposal.quantity <= offer.quantity && proposal.quantity <= stock.quantity &&
            stock.card.id == offer.card.id && stock.finish == offer.finish && !stock.card.isLocal &&
            proposal.offeredItems.all { item ->
                val data = proposal.requesterUserKey?.let { users[it] }
                val owned = data?.possessions?.firstOrNull { it.id == item.itemId }
                owned != null && owned.cardId == item.card.id && owned.finish == item.finish &&
                    owned.quantity >= item.quantity
            }
    }

    private fun MockState.participating(me: StoredProfile, proposalId: String): StoredProposal? =
        social.proposals.firstOrNull {
            it.id == proposalId && (it.requesterId == me.id || it.ownerId == me.id)
        }

    private fun <T> paged(
        page: Int,
        pageSize: Int,
        block: (from: Int, size: Int) -> T
    ): Response<T> = when {
        page < 1 -> responses.invalidQuery("page")
        pageSize !in 1..MAX_PAGE_SIZE -> responses.invalidQuery("pageSize")
        else -> Response.success(HTTP_OK, block((page - 1) * pageSize, pageSize))
    }

    private suspend fun <T> answer(
        sync: Boolean = false,
        block: (MockState, StoredProfile) -> Response<T>
    ): Response<T> {
        delay(latencyMillis)
        if (sync) syncInventory()
        val identity: MockIdentity? = server.currentIdentity()
        return server.transaction { state ->
            val (id, username) = state.socialIdentity(identity)
                ?: return@transaction responses.error(
                    MockResponses.HTTP_UNAUTHORIZED,
                    "UNAUTHORIZED"
                )
            block(state, state.social.profileOf(id, username))
        }
    }

    private class Responses(val json: Json) {
        private val common = MockResponses(json)

        fun <T> error(status: Int, code: String): Response<T> = common.error(status, code)

        fun <T> invalid(field: String, code: String): Response<T> = common.invalid(field, code)

        fun <T> invalidQuery(field: String): Response<T> =
            common.error(MockResponses.HTTP_BAD_REQUEST, "INVALID_QUERY", field to "INVALID")

        fun <T> notFound(code: String): Response<T> =
            common.error(MockResponses.HTTP_NOT_FOUND, code)

        fun <T> conflict(code: String): Response<T> =
            common.error(MockResponses.HTTP_CONFLICT, code)
    }

    companion object {
        private const val DEFAULT_LATENCY_MILLIS = 500L
        private const val MAX_PAGE_SIZE = 100
        private const val HTTP_FORBIDDEN = 403
        private const val INCOMING = "incoming"
        private const val OUTGOING = "outgoing"
        private const val PENDING = "pending"
        private const val ACCEPTED = "accepted"
        private const val REJECTED = "rejected"
        private const val CANCELLED = "cancelled"
        private const val ACTIVE = "active"
        private const val WITHDRAWN = "withdrawn"
        private const val ACCEPT = "accept"
        private const val REJECT = "reject"
        private const val CANCEL = "cancel"
        private val FINISHES = setOf("normal", "holo", "reverse")
        private val PROPOSAL_STATUSES = setOf(PENDING, ACCEPTED, REJECTED, CANCELLED, "completed")

        private fun StoredProfile.toPublic() =
            PublicProfileDto(id, username, visibility, displayName, avatarUrl)

        private fun MockSocialState.publicOf(id: String) =
            profile(id)?.toPublic() ?: PublicProfileDto(id, "", "private")

        private fun StoredFriendRequest.toDto(social: MockSocialState) =
            FriendRequestDto(id, social.publicOf(senderId), social.publicOf(recipientId), status)

        private fun StoredOffer.toDto(social: MockSocialState) = OfferDto(
            id = id,
            owner = social.publicOf(ownerId),
            offeredCard = OfferedCardDto(card, finish),
            quantity = quantity,
            status = status,
            revision = revision
        )

        private fun StoredProposal.toDto(social: MockSocialState) = ProposalDto(
            id = id,
            offerId = offerId,
            requester = social.publicOf(requesterId),
            owner = social.publicOf(ownerId),
            quantity = quantity,
            status = status,
            revision = revision,
            offeredCards = offeredItems.map { ProposalCardDto(it.card, it.finish, it.quantity) }
        )
    }
}
