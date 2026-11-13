package ca.cstjean.pokeledger.domain.inventory

import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SearchInputError

/**
 * Order of the inventory (Q15): by card name, or by extension then collector number ([SET], which is also the
 * « Par extension » view of the Inventaire tab). The Inventaire tab adds the rarest first ([RARITY]) and the
 * copies owned of a card, most first ([QUANTITY]) or fewest first ([QUANTITY_ASC]). The possessions of a card
 * stay together.
 */
enum class InventorySort(val apiValue: String) {
    NAME("name"),
    SET("set"),
    RARITY("rarity"),
    QUANTITY("quantity"),
    QUANTITY_ASC("quantity_asc")
}

/**
 * Order of the extensions of « Par extension »: by name (the default), or by the number of cards the account
 * owns of them, most first ([CARDS]) or fewest first ([CARDS_ASC]).
 */
enum class ShelfSort(val apiValue: String) {
    NAME("name"),
    CARDS("cards"),
    CARDS_ASC("cards_asc")
}

/**
 * Quantity of **one possession** (one card in one finish), never the total of the card (Q15, decided by
 * the PO): with 1 normal + 1 holo, « at least 2 » matches nothing.
 */
sealed interface QuantityFilter {
    val value: Int

    data class Exactly(override val value: Int) : QuantityFilter

    data class AtLeast(override val value: Int) : QuantityFilter

    companion object {
        /** The duplicates view: a possession has a duplicate from 2 copies (Q7). */
        val DUPLICATES: QuantityFilter = AtLeast(2)
    }
}

/**
 * Criteria of the inventory, all combined (RM-INV-12, Q15); the empty filter lists everything. [text] is
 * a name or a national Pokédex number, according to [field]. [cardId] lists the possessions of one card
 * (the card detail).
 */
data class InventoryFilter(
    val text: String = "",
    val field: SearchField = SearchField.NAME,
    val setId: String? = null,
    val rarity: String? = null,
    val finish: Finish? = null,
    val quantity: QuantityFilter? = null,
    val sort: InventorySort = InventorySort.NAME,
    val cardId: String? = null,
    /** The order of the extensions in « Par extension »; like [sort], it is not a criterion. */
    val shelfSort: ShelfSort = ShelfSort.NAME,
    /** National Pokédex number of the Pokémon filter; combined with every other criterion. */
    val pokemon: Int? = null
) {
    private val query get() = CardQuery(text = text, field = this.field)

    /** The name to send, or null. */
    val name: String?
        get() = text.trim().takeIf { this.field == SearchField.NAME && it.isNotEmpty() }

    /** The Pokédex number typed in the search, or null (also null while the text is invalid). */
    val pokedexNumber: Int? get() = query.pokedexNumber

    /** The one Pokédex number to send: the Pokémon filter, or the number typed in the search. */
    val pokedexFilter: Int? get() = pokemon ?: pokedexNumber

    /** The Pokémon filter and a typed Pokédex number disagree: no possession can match both. */
    val isContradictory: Boolean
        get() = pokemon != null && pokedexNumber != null && pokemon != pokedexNumber

    /** True when a criterion narrows the list; the order is not a criterion. */
    val isEmpty: Boolean
        get() = text.isBlank() && setId == null && rarity == null && finish == null &&
            quantity == null && cardId == null && pokemon == null

    /** The error of the text for its [field], or null when the filter can be sent. */
    fun validate(): SearchInputError? = query.validate()

    companion object {
        /** `setId` of the cards that belong to no official extension (the personal cards). */
        const val PERSONAL_SET = "personal"

        /** The search fields of the inventory: its possessions have no collector number filter (Q15). */
        val SEARCH_FIELDS = listOf(SearchField.NAME, SearchField.POKEDEX_NUMBER)
    }
}
