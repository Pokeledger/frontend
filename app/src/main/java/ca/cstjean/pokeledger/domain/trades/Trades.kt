package ca.cstjean.pokeledger.domain.trades

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.profile.PublicProfile

// Friends, trade offers, proposals and contact (docs/api/trades-contract.md). No payment,
// delivery, chat or location; no stock is ever changed by a trade (completing a trade has no route).

enum class FriendRequestStatus(val apiValue: String) {
    PENDING("pending"),
    ACCEPTED("accepted"),
    REJECTED("rejected");

    companion object {
        fun fromApi(value: String?) = entries.firstOrNull { it.apiValue == value }
    }
}

/** Requests received by the account, or sent by it. */
enum class Direction(val apiValue: String) { INCOMING("incoming"), OUTGOING("outgoing") }

data class FriendRequest(
    val id: String,
    val sender: PublicProfile,
    val recipient: PublicProfile,
    val status: FriendRequestStatus
)

enum class OfferStatus(val apiValue: String) {
    ACTIVE("active"),
    WITHDRAWN("withdrawn"),
    UNAVAILABLE("unavailable");

    companion object {
        fun fromApi(value: String?) = entries.firstOrNull { it.apiValue == value }
    }
}

/**
 * A copy offered for trade. Redacted by the server: neither the owner's possession, total quantity, duplicates,
 * cover nor photo; only the card, its finish and the [quantity] offered.
 */
data class TradeOffer(
    val id: String,
    val owner: PublicProfile,
    val card: CatalogCard,
    val finish: Finish,
    val quantity: Int,
    val status: OfferStatus,
    val revision: Int
)

enum class ProposalStatus(val apiValue: String) {
    PENDING("pending"),
    ACCEPTED("accepted"),
    REJECTED("rejected"),
    CANCELLED("cancelled"),
    COMPLETED("completed");

    companion object {
        fun fromApi(value: String?) = entries.firstOrNull { it.apiValue == value }
    }
}

/** A possession offered in return; private ids are sent only to the server. */
data class ProposalItem(val itemId: String, val quantity: Int)

/** The redacted snapshot shown only to the proposal's participants. */
data class ProposalCard(val card: CatalogCard, val finish: Finish, val quantity: Int)

/**
 * Whether the server attached the cards offered in return. A server without the extension creates the plain
 * proposal and drops them: the proposal exists all the same, and sending it again would duplicate it.
 * The snapshots carry no possession id, so their quantities are compared.
 */
fun TradeProposal.carries(items: List<ProposalItem>): Boolean =
    items.map { it.quantity }.sorted() == offeredCards.map { it.quantity }.sorted()

/** A request on an offer: [quantity] copies of it. Seen by its two participants only. */
data class TradeProposal(
    val id: String,
    val offerId: String,
    val requester: PublicProfile,
    val owner: PublicProfile,
    val quantity: Int,
    val status: ProposalStatus,
    val revision: Int,
    val offeredCards: List<ProposalCard> = emptyList()
)

/** What a participant chose to share, once the server allows it (accepted proposal). */
data class TradeContact(val profileId: String, val username: String, val contactMessage: String?)

/** The filters of `GET /trade-offers`; null or false means no filter. */
data class OfferQuery(
    val name: String? = null,
    val setId: String? = null,
    val rarity: String? = null,
    val finish: Finish? = null,
    val cardId: String? = null,
    val nationalPokedexNumber: Int? = null,
    val ownerId: String? = null,
    val matchesMyWishlist: Boolean = false
)

/** One page of a list of pagination P (`page` from 1, `total` over the whole filtered list). */
data class TradePage<T>(val items: List<T>, val page: Int, val pageSize: Int, val total: Int) {
    val hasMore: Boolean get() = page.toLong() * pageSize < total
}

/** Why the server refused a social request, from its error code. */
enum class TradeRefusal {
    /** `400 VALIDATION_FAILED`, e.g. a quantity above the stock or an unknown identifier format. */
    INVALID,

    /** `404`: unknown, or not visible to this account. Nothing is shown of it. */
    NOT_FOUND,

    /** `409 FRIEND_REQUEST_ALREADY_EXISTS`: already friends, or a request is pending. */
    ALREADY_EXISTS,

    /** `409 OFFER_UNAVAILABLE`: withdrawn, or the stock no longer allows it. */
    OFFER_UNAVAILABLE,

    /** `409 REVISION_CONFLICT`: changed meanwhile; read it again. */
    REVISION_CONFLICT,

    /** `409 INVALID_TRANSITION`: the proposal is no longer in a state that allows this action. */
    INVALID_TRANSITION,

    /** `403 CONTACT_NOT_AVAILABLE`: no accepted proposal (or cancelled since). */
    CONTACT_NOT_AVAILABLE
}

sealed interface TradeResult<out T> {
    data class Success<T>(val value: T) : TradeResult<T>
    data class Refused(val refusal: TradeRefusal) : TradeResult<Nothing>
    data class Failed(val failure: RequestFailure) : TradeResult<Nothing>
}

@Suppress("TooManyFunctions") // One function per route of the contract.
interface TradeRepository {
    suspend fun sendFriendRequest(recipientId: String): TradeResult<FriendRequest>

    suspend fun friendRequests(
        direction: Direction,
        page: Int
    ): TradeResult<TradePage<FriendRequest>>

    suspend fun acceptFriendRequest(id: String): TradeResult<FriendRequest>

    suspend fun rejectFriendRequest(id: String): TradeResult<FriendRequest>

    suspend fun friends(page: Int): TradeResult<TradePage<PublicProfile>>

    suspend fun removeFriend(profileId: String): TradeResult<String>

    suspend fun publishOffer(itemId: String, quantity: Int): TradeResult<TradeOffer>

    suspend fun changeOffer(offer: TradeOffer, quantity: Int): TradeResult<TradeOffer>

    suspend fun withdrawOffer(offer: TradeOffer): TradeResult<String>

    suspend fun offers(query: OfferQuery, page: Int): TradeResult<TradePage<TradeOffer>>

    suspend fun offer(id: String): TradeResult<TradeOffer>

    suspend fun propose(
        offerId: String,
        quantity: Int,
        offeredItems: List<ProposalItem> = emptyList()
    ): TradeResult<TradeProposal>

    suspend fun proposals(
        direction: Direction,
        status: ProposalStatus?,
        page: Int
    ): TradeResult<TradePage<TradeProposal>>

    suspend fun proposal(id: String): TradeResult<TradeProposal>

    suspend fun accept(proposal: TradeProposal): TradeResult<TradeProposal>

    suspend fun reject(proposal: TradeProposal): TradeResult<TradeProposal>

    suspend fun cancel(proposal: TradeProposal): TradeResult<TradeProposal>

    /** Marks an accepted trade done in person (either participant); no inventory changes. */
    suspend fun complete(proposal: TradeProposal): TradeResult<TradeProposal>

    suspend fun contact(proposalId: String): TradeResult<List<TradeContact>>
}
