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

@Serializable
data class LocalCardRequestDto(
    val name: String,
    val collectorNumber: String? = null,
    /** `Pokémon`, `Trainer` or `Energy`, as the `supertype` of a catalog card. */
    val supertype: String,
    val rarity: String? = null,
    val verificationId: String
)

@Serializable
data class PossessionDto(
    val id: String,
    val card: CatalogCardDto,
    val finish: String,
    val quantity: Int,
    /** `max(quantity - 1, 0)`, counted by the server (Q7). */
    val duplicates: Int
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
