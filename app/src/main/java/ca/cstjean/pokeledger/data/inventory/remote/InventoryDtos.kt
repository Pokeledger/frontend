package ca.cstjean.pokeledger.data.inventory.remote

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import kotlinx.serialization.Serializable

// JSON shapes of the inventory contract (docs/api/inventory.md).

@Serializable
data class AddItemRequestDto(val cardId: String, val finish: String, val quantity: Int)

@Serializable
data class ChangeFinishRequestDto(val finish: String, val quantity: Int? = null)

@Serializable
data class RemovedItemDto(val id: String)

/**
 * A3.7: a personal card and its possession, created together at the confirmation only; Core verifies again that
 * the catalog does not know the card. `supertype`, `rarity` and optional number/set wait for a backend decision.
 */
@Serializable
data class LocalItemRequestDto(
    val name: String,
    val number: String,
    val setId: String,
    val finish: String,
    val quantity: Int
)

@Serializable
data class PossessionDto(
    val id: String,
    val card: CatalogCardDto,
    val finish: String,
    val quantity: Int,
    /** `max(quantity - 1, 0)`, counted by the server (Q7). */
    val duplicates: Int,
    /**
     * The photo of this copy sent by the user (`PUT /collection/items/{id}/photo`, proposed), shown instead
     * of the catalog picture. Absent without a photo.
     */
    val photoUrl: String? = null,
    /** The copy shown in the inventory for its card (`PUT /collection/items/{id}/cover`, proposed). */
    val cover: Boolean = false
)

/**
 * One extension of `GET /collection/sets`: [setId] and [setName] are absent for the personal cards, [cardCount]
 * is how many cards the account owns of it, and [items] are the possessions of the first of them.
 */
@Serializable
data class SetShelfDto(
    val setId: String? = null,
    val setName: String? = null,
    val cardCount: Int,
    val items: List<PossessionDto>
)

@Serializable
data class SetShelfPageDto(
    val items: List<SetShelfDto>,
    val page: Int,
    val pageSize: Int,
    val total: Int
)

@Serializable
data class PossessionPageDto(
    val items: List<PossessionDto>,
    val page: Int,
    val pageSize: Int,
    val total: Int
)

@Serializable
data class CollectionSummaryDto(val copies: Long, val distinctCards: Int, val duplicates: Long)
