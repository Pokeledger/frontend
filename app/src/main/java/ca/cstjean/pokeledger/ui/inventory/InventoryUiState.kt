package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.SetShelf

/** The two tabs of Collection. */
enum class CollectionSection { INVENTORY, BINDERS }

/**
 * State of the inventory (Collection, Inventaire tab). Three distinct situations (RM-INV-15): loading
 * ([isLoading]), error ([failure] with nothing to show) and empty (nothing to show, with neither of the others).
 * « Par extension » (the default) lists [shelves], a page of extensions at a time, each with its first cards;
 * « Par carte » lists [items], the possessions loaded, one per card and finish, and the grid shows [cards].
 */
data class InventoryUiState(
    val filter: InventoryFilter = InventoryFilter(),
    val items: List<Possession> = emptyList(),
    val shelves: List<SetShelf> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val failure: RequestFailure? = null,
    val page: Int = 0,
    val hasMore: Boolean = false,
    /** The tab shown; kept here so it survives a visit to a card, an extension or a binder. */
    val section: CollectionSection = CollectionSection.INVENTORY
) {
    val cards: List<OwnedCard> get() = OwnedCard.group(items)

    /** « Par extension »: rows of extensions instead of a grid of cards. */
    val isByExtension: Boolean get() = filter.sort == InventorySort.SET

    /** Nothing to show in the current view. */
    val isEmptyList: Boolean get() = if (isByExtension) shelves.isEmpty() else items.isEmpty()
}
