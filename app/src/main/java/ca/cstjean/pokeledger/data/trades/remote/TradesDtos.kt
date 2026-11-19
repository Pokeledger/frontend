package ca.cstjean.pokeledger.data.trades.remote

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.profile.remote.PublicProfileDto
import kotlinx.serialization.Serializable

// JSON shapes of the trades contract (docs/api/trades-contract.md). Identifiers are opaque text.

@Serializable
data class FriendRequestBodyDto(val recipientId: String)

@Serializable
data class FriendRequestDto(
    val id: String,
    val sender: PublicProfileDto,
    val recipient: PublicProfileDto,
    val status: String
)

@Serializable
data class FriendRequestPageDto(
    val items: List<FriendRequestDto>,
    val page: Int,
    val pageSize: Int,
    val total: Int
)

@Serializable
data class ProfilePageDto(
    val items: List<PublicProfileDto>,
    val page: Int,
    val pageSize: Int,
    val total: Int
)

/** `{id}` answered by a deletion. */
@Serializable
data class DeletedDto(val id: String)

@Serializable
data class CreateOfferDto(val itemId: String, val quantity: Int)

@Serializable
data class ChangeOfferDto(val quantity: Int, val expectedRevision: Int)

@Serializable
data class OfferedCardDto(val card: CatalogCardDto, val finish: String)

@Serializable
data class OfferDto(
    val id: String,
    val owner: PublicProfileDto,
    val offeredCard: OfferedCardDto,
    val quantity: Int,
    val status: String,
    val revision: Int
)

@Serializable
data class OfferPageDto(val items: List<OfferDto>, val page: Int, val pageSize: Int, val total: Int)

@Serializable
data class CreateProposalDto(
    val offerId: String,
    val quantity: Int,
    val offeredItems: List<ProposalItemDto> = emptyList()
)

@Serializable
data class ProposalItemDto(val itemId: String, val quantity: Int)

@Serializable
data class ProposalCardDto(val card: CatalogCardDto, val finish: String, val quantity: Int)

@Serializable
data class ExpectedRevisionDto(val expectedRevision: Int)

@Serializable
data class ProposalDto(
    val id: String,
    val offerId: String,
    val requester: PublicProfileDto,
    val owner: PublicProfileDto,
    val quantity: Int,
    val status: String,
    val revision: Int,
    val offeredCards: List<ProposalCardDto> = emptyList()
)

@Serializable
data class ProposalPageDto(
    val items: List<ProposalDto>,
    val page: Int,
    val pageSize: Int,
    val total: Int
)

@Serializable
data class ContactParticipantDto(
    val profileId: String,
    val username: String,
    val contactMessage: String?
)

@Serializable
data class ContactDto(val participants: List<ContactParticipantDto>)
