package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession

/** The two tabs of Collection. */
enum class CollectionSection { INVENTORY, BINDERS }

/**
 * State of the inventory (Collection, Inventaire tab). Three distinct situations (RM-INV-15): loading
 * ([isLoading]), error ([failure] with no [items]) and empty ([items] empty with neither of the others).
 * [items] holds the possessions loaded, one per card and finish; the grid shows [cards], one per card.
 */
data class InventoryUiState(
    val filter: InventoryFilter = InventoryFilter(),
    val items: List<Possession> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val failure: RequestFailure? = null,
    val page: Int = 0,
    val hasMore: Boolean = false,
    val sets: List<CardSet> = emptyList(),
    /** The tab shown; kept here so it survives a visit to a card or a binder. */
    val section: CollectionSection = CollectionSection.INVENTORY
) {
    val cards: List<OwnedCard> get() = OwnedCard.group(items)
}
