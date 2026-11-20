package ca.cstjean.pokeledger.domain.catalog

import java.time.LocalDate

/**
 * A card the user can own: from the catalog, or a personal card ([isLocal]). [id] is the identifier
 * Core gives (the opaque provider id for a catalog card, such as `sv3pt5-133`). A personal card has no
 * [setId] nor [setName]: it never belongs to an official set. [collectorNumber] is the number printed on
 * the card (`133/165`), distinct from the national Pokédex numbers in [pokedexNumbers].
 */
data class CatalogCard(
    val id: String,
    val name: String,
    val collectorNumber: String?,
    val setName: String?,
    val category: CardCategory,
    val rarity: String?,
    val availableFinishes: List<Finish>,
    val isLocal: Boolean,
    val setId: String? = null,
    val pokedexNumbers: List<Int> = emptyList(),
    val imageUrl: String? = null,
    /** Name of the card this one evolves from, when known (binder lineage sort, RM-BND-06). */
    val evolvesFrom: String? = null,
    /** Secret card (beyond the printed total, RM-CAT-05); null when the server cannot tell. */
    val isSecret: Boolean? = null
)

/** An extension of the catalog. One that is not [supported] is shown but cannot be browsed (RM-CAT-09). */
data class CardSet(
    val id: String,
    val name: String,
    val supported: Boolean = true,
    /** Release date of the extension, null when unknown (shown last in the recent order). */
    val releaseDate: LocalDate? = null
)

/** Order of `GET /sets`: most recent first (the default), or by name. */
enum class SetSort(val apiValue: String) {
    RECENT("release_date_desc"),
    NAME("name_asc")
}
