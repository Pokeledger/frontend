package ca.cstjean.pokeledger.data.catalog.remote

import kotlinx.serialization.Serializable

// JSON shapes of the catalog contract (docs/api/inventory.md). Field names follow the `catalog.cards`
// table of Core (id, setId, name, number, rarity, supertype, types, imageSmall); the other fields are
// proposed by the frontend.

@Serializable
data class CatalogCardDto(
    val id: String,
    val name: String,
    val setId: String? = null,
    val setName: String? = null,
    /** Number printed on the card, without the set size (`133`); for a personal card, as typed. */
    val number: String? = null,
    /** Size of the set printed after the number (`165`), when the set has one. */
    val printedTotal: Int? = null,
    val rarity: String? = null,
    val supertype: String? = null,
    val types: List<String> = emptyList(),
    val nationalPokedexNumbers: List<Int> = emptyList(),
    val imageSmall: String? = null,
    /**
     * Name of the card this one evolves from (`"Eevee"` for Vaporeon), when the provider gives it. Proposed:
     * Core keeps it only in the card detail (RM-BND-06). Absent means unknown, never "no evolution".
     */
    val evolvesFrom: String? = null,
    val availableFinishes: List<String> = emptyList(),
    val isLocal: Boolean = false,
    /** C1: true for a secret card, null when Core cannot tell (RM-CAT-05). */
    val isSecret: Boolean? = null
)

@Serializable
data class CatalogPageDto(
    val items: List<CatalogCardDto>,
    val page: Int,
    val pageSize: Int,
    val total: Int
)

@Serializable
data class CardSetDto(
    val id: String,
    val name: String,
    val printedTotal: Int? = null,
    /** `YYYY-MM-DD`, or null when unknown (O1.1). */
    val releaseDate: String? = null,
    val supported: Boolean = true
)

@Serializable
data class CardSetListDto(val items: List<CardSetDto>)

/** A3.8: the card sought, by extension, name and printed number (all required by Core main). */
@Serializable
data class CardCriteriaDto(val setId: String, val name: String, val number: String)

@Serializable
data class CardVerificationDto(val type: String, val criteria: CardCriteriaDto)

/**
 * `201 {status:"found",id}`, `{status:"absent"}` or `{status:"unavailable"}` (A3.8). Found gives the id to read
 * again; nothing is created; unavailable is a verdict, never "absent".
 */
@Serializable
data class VerificationVerdictDto(val status: String, val id: String? = null)

/** What was read on a physical card; absent fields are not sent. */
@Serializable
data class MatchRequestDto(
    val name: String? = null,
    val collectorNumber: String? = null,
    val pokedexNumber: Int? = null
)

/** A Pokémon of `GET /pokemon` (proposed): its national Pokédex number and the provider's name. */
@Serializable
data class PokemonDto(val nationalPokedexNumber: Int, val name: String)

@Serializable
data class PokemonListDto(val items: List<PokemonDto>)
