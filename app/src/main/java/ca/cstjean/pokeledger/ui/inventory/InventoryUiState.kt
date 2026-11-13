package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.PokemonSpecies
import ca.cstjean.pokeledger.domain.catalog.SearchInputError
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.CollectionSummary
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.SetShelf

/**
 * State of a list of the Collection (Inventaire or Doubles tab). Distinct situations (RM-INV-15): invalid
 * text ([inputError], nothing sent), loading ([isLoading]), error ([failure] with nothing to show) and empty
 * (nothing to show, with none of the others). [isRefreshing] reloads while the cards stay on screen.
 * [items] holds the possessions loaded, one per card and finish; the grid shows [cards], one per card.
 * The Inventaire tab has the « Par extension » view ([hasShelves], and the default order): it lists [shelves],
 * a page of extensions at a time, each with its first cards, instead of [items]. [summary] is only loaded by
 * the Doubles tab; [summaryFailed] says it could not be read.
 */
data class InventoryUiState(
    val filter: InventoryFilter = InventoryFilter(),
    val items: List<Possession> = emptyList(),
    val shelves: List<SetShelf> = emptyList(),
    val hasShelves: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val failure: RequestFailure? = null,
    val inputError: SearchInputError? = null,
    val page: Int = 0,
    val hasMore: Boolean = false,
    val sets: List<CardSet> = emptyList(),
    /** The Pokémon of the Pokémon filter. */
    val pokemon: List<PokemonSpecies> = emptyList(),
    val summary: CollectionSummary? = null,
    val summaryFailed: Boolean = false,
    val summaryLoading: Boolean = false,
    val setsLoading: Boolean = false,
    /** Incremented by each new list (criteria changed, « Réessayer »); a pull keeps it. */
    val listId: Int = 0,
    val scroll: GridScroll = GridScroll(),
    /** The filters of the Inventaire tab are shown (hidden at first: the list gets the room). */
    val filtersOpen: Boolean = false
) {
    /** How many filters narrow the list (Rareté, Finition, Pokémon); the order is not one. */
    val activeFilters: Int get() = listOfNotNull(filter.rarity, filter.finish, filter.pokemon).size

    val cards: List<OwnedCard> get() = OwnedCard.group(items)

    /** « Par extension »: rows of extensions instead of a grid of cards. */
    val isByExtension: Boolean get() = hasShelves && filter.sort == InventorySort.SET

    /** Nothing to show in the current view. */
    val isEmptyList: Boolean get() = if (isByExtension) shelves.isEmpty() else items.isEmpty()

    /** Where to show the grid from: the position saved for this very list, or the top. */
    val initialScroll: GridScroll get() = scroll.takeIf { it.listId == listId }
        ?: GridScroll(listId)
}

/** First visible item of the grid of the list [listId], and its offset in pixels. */
data class GridScroll(val listId: Int = 0, val index: Int = 0, val offset: Int = 0)
