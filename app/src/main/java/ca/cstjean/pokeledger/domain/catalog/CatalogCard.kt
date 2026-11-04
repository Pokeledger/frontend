package ca.cstjean.pokeledger.domain.catalog

/**
 * A card the user can own: from the catalog, or a personal card ([isLocal]). [id] is the PokeLedger
 * identifier, never the Cardex one. A personal card has no [setName]: it never belongs to an official set.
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
    /** Picture of the card, when the catalog has one: it helps tell variants apart. */
    val imageUrl: String? = null,
    /** National Pokédex number of a Pokémon card; not the number printed in the set. */
    val pokedexNumber: Int? = null
)
