package ca.cstjean.pokeledger.data.catalog.remote

import kotlinx.serialization.Serializable

// JSON shapes of the catalog contract (docs/api/inventory.md).

@Serializable
data class CatalogCardDto(
    val id: String,
    val name: String,
    val collectorNumber: String? = null,
    val setName: String? = null,
    val category: String,
    val rarity: String? = null,
    val availableFinishes: List<String> = emptyList(),
    val isLocal: Boolean = false,
    val imageUrl: String? = null,
    val pokedexNumber: Int? = null
)

@Serializable
data class CatalogPageDto(
    val items: List<CatalogCardDto>,
    val page: Int,
    val pageSize: Int,
    val total: Int
)

@Serializable
data class VerifyRequestDto(val name: String, val collectorNumber: String? = null)

@Serializable
data class VerifyResponseDto(
    val verdict: String,
    val verificationId: String? = null,
    val matches: List<CatalogCardDto> = emptyList()
)

/** What was read on a physical card; absent fields are not sent. */
@Serializable
data class MatchRequestDto(
    val name: String? = null,
    val collectorNumber: String? = null,
    val pokedexNumber: Int? = null
)
