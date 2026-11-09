package ca.cstjean.pokeledger.data.inventory.mock

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter

/**
 * Filters and order of `GET /collection/items` and `GET /collection/summary`, as docs/api/inventory.md
 * proposes them. Every criterion is optional and they are all combined.
 */
internal data class MockInventoryCriteria(
    val name: String? = null,
    val setId: String? = null,
    val rarity: String? = null,
    val finish: String? = null,
    val cardId: String? = null,
    val pokedexNumber: Int? = null,
    val quantity: Int? = null,
    val minQuantity: Int? = null,
    val sort: String? = null
) {
    /** The field refused, with its code, or null when every criterion is valid. */
    fun invalidField(): Pair<String, String>? = when {
        (name?.trim()?.length ?: 0) > NAME_MAX -> "name" to "TOO_LONG"

        finish != null && Finish.fromApi(finish) == null -> "finish" to "INVALID"

        pokedexNumber != null && pokedexNumber !in 1..POKEDEX_MAX ->
            "nationalPokedexNumber" to "INVALID"

        quantity != null && quantity < 1 -> "quantity" to "NOT_POSITIVE"

        minQuantity != null && minQuantity < 1 -> "minQuantity" to "NOT_POSITIVE"

        sort != null && sort !in SORTS -> "sort" to "INVALID"

        else -> null
    }

    fun matches(item: PossessionDto): Boolean = cardMatches(item.card) &&
        (finish == null || item.finish == finish) &&
        (quantity == null || item.quantity == quantity) &&
        (minQuantity == null || item.quantity >= minQuantity)

    // The personal cards belong to no extension: `setId=personal` asks for them.
    private fun inSet(card: CatalogCardDto): Boolean = when (setId) {
        null -> true
        InventoryFilter.PERSONAL_SET -> card.setId == null
        else -> card.setId == setId
    }

    private fun cardMatches(card: CatalogCardDto): Boolean =
        (name.isNullOrBlank() || card.name.contains(name.trim(), ignoreCase = true)) &&
            inSet(card) &&
            (rarity == null || card.rarity.equals(rarity, ignoreCase = true)) &&
            (cardId == null || card.id == cardId) &&
            (pokedexNumber == null || pokedexNumber in card.nationalPokedexNumbers)

    /**
     * `name` (default): card name, then card, then finish. `set`: extension name (personal cards, without
     * an extension, last), then collector number, then the same keys. `rarity`: the rarest first.
     * `quantity` / `quantity_asc`: the copies owned of the card, in every finish ([totals] by card id), most or
     * fewest first. The finishes of a card always follow each other, so the app can group them into one tile.
     */
    fun order(totals: Map<String, Int> = emptyMap()): Comparator<PossessionDto> {
        val byName = compareBy<PossessionDto>(
            { it.card.name.lowercase() },
            { it.card.id },
            { finishOrder(it.finish) }
        )
        return when (sort) {
            SORT_SET -> compareBy<PossessionDto>(
                { it.card.setName == null },
                { it.card.setName?.lowercase() },
                { numberValue(it.card.number) },
                { it.card.number?.lowercase() }
            ).then(byName)

            SORT_RARITY -> compareByDescending<PossessionDto> {
                rarityRank(it.card.rarity)
            }.then(byName)

            SORT_QUANTITY -> compareByDescending<PossessionDto> {
                totals[it.card.id] ?: 0
            }.then(byName)

            SORT_QUANTITY_ASC -> compareBy<PossessionDto> { totals[it.card.id] ?: 0 }.then(byName)

            else -> byName
        }
    }

    companion object {
        const val SORT_NAME = "name"
        const val SORT_SET = "set"
        const val SORT_RARITY = "rarity"
        const val SORT_QUANTITY = "quantity"
        const val SORT_QUANTITY_ASC = "quantity_asc"
        private val SORTS =
            setOf(SORT_NAME, SORT_SET, SORT_RARITY, SORT_QUANTITY, SORT_QUANTITY_ASC)

        // The rarities of the simulated catalog, from the most common to the rarest (to confirm with the provider).
        private val RARITY_ORDER = listOf(
            "Common", "Uncommon", "Promo", "Rare", "Double Rare", "Illustration Rare",
            "Special Illustration Rare", "Hyper Rare", "Rare Secret"
        )

        private fun rarityRank(rarity: String?): Int =
            RARITY_ORDER.indexOfFirst { it.equals(rarity, ignoreCase = true) }

        private const val NAME_MAX = 100
        private const val POKEDEX_MAX = 1025

        private fun finishOrder(apiValue: String) =
            Finish.fromApi(apiValue)?.ordinal ?: Int.MAX_VALUE

        // « 25 » before « 133 », and a number without digits (« TG01 » has some, « SWSH » none) last.
        private fun numberValue(number: String?): Long =
            number?.takeWhile(Char::isDigit)?.take(MAX_DIGITS)?.toLongOrNull() ?: Long.MAX_VALUE

        private const val MAX_DIGITS = 9
    }
}
