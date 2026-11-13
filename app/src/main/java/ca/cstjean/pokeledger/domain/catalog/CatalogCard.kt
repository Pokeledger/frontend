package ca.cstjean.pokeledger.domain.catalog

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
    val evolvesFrom: String? = null
)

/** An extension of the catalog. One that is not [supported] is shown but cannot be browsed (RM-CAT-09). */
data class CardSet(val id: String, val name: String, val supported: Boolean = true)
