package ca.cstjean.pokeledger.domain.goals

import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import javax.inject.Inject

/**
 * The photos of the user's own copies, for the cards a goal shows as acquired (P2A26E1-152): a goal only
 * knows its cards, the photos belong to the possessions of the inventory. The inventory is read a page of
 * [PAGE_SIZE] at a time and each card gets the photo the inventory grid shows ([OwnedCard.photoUrl]: the copy
 * chosen to show it, otherwise holo, reverse, then normal). A card without a photo has no entry: its catalog
 * picture stays. A failed page keeps the photos already read; nothing is invented.
 */
class OwnedPhotos @Inject constructor(private val inventory: InventoryRepository) {

    /** The photo of each card of [cardIds] that has one, by card id; empty when [cardIds] is. */
    suspend fun of(cardIds: Set<String>): Map<String, String> {
        if (cardIds.isEmpty()) return emptyMap()
        val possessions = mutableListOf<Possession>()
        var page = 1
        var more = true
        while (more) {
            val result = inventory.list(page = page, pageSize = PAGE_SIZE)
            val items = (result as? InventoryResult.Success)?.possessions?.items.orEmpty()
            possessions += items
            // The total counts possessions: done once the pages cover it, a page comes back empty, or fails.
            more = items.isNotEmpty() &&
                page.toLong() * PAGE_SIZE < (result as InventoryResult.Success).possessions.total
            page++
        }
        return OwnedCard.group(possessions)
            .filter { it.card.id in cardIds }
            .mapNotNull { owned -> owned.photoUrl?.let { owned.card.id to it } }
            .toMap()
    }

    private companion object {
        /** The largest page the inventory gives. */
        const val PAGE_SIZE = 50
    }
}
