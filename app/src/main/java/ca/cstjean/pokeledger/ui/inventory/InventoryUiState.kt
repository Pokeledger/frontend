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

    /** The cards under their extension, in the order of the list (the server sorts them by extension). */
    val groups: List<SetGroup>
        get() = cards.fold(mutableListOf<SetGroup>()) { groups, owned ->
            val key = owned.card.setId ?: owned.card.setName ?: PERSONAL
            val last = groups.lastOrNull()
            if (last != null && last.key == key) {
                groups[groups.lastIndex] = last.copy(cards = last.cards + owned)
            } else {
                groups += SetGroup(key, owned.card.setName, listOf(owned))
            }
            groups
        }

    companion object {
        /** The key of the group of the cards that belong to no official extension. */
        const val PERSONAL = "personal"
    }
}

/** The cards of one extension; [setName] is null for the personal cards. */
data class SetGroup(val key: String, val setName: String?, val cards: List<OwnedCard>)
