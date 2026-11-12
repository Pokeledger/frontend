package ca.cstjean.pokeledger.domain.goals

import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The photos of the user's own copies, for the cards a goal shows as acquired (P2A26E1-152): a goal only
 * knows its cards, the photos belong to the possessions of the inventory. The inventory is read a page of
 * [PAGE_SIZE] at a time and each card gets the photo the inventory grid shows ([OwnedCard.photoUrl]: the copy
 * chosen to show it, otherwise holo, reverse, then normal). A card without a photo has no entry: its catalog
 * picture stays; nothing is invented.
 *
 * A complete reading is kept until the inventory changes in this app ([InventoryChanges], photos included), so
 * showing the goals again reads nothing; [refresh] (a pull) reads it again, for the changes made on another
 * phone. Shared by the goals list and the page of a goal.
 */
@Singleton
class OwnedPhotos @Inject constructor(
    private val inventory: InventoryRepository,
    private val changes: InventoryChanges
) {
    /** What was read, and whether every page was: a partial reading keeps what is known, never all of it. */
    data class Result(val photos: Map<String, String>, val complete: Boolean)

    private val lock = Mutex()
    private var cached: Map<String, String>? = null
    private var cachedVersion: Long? = null

    /** The photo of each card of [cardIds] that has one, by card id; nothing is read when [cardIds] is empty. */
    suspend fun of(cardIds: Set<String>, refresh: Boolean = false): Result {
        if (cardIds.isEmpty()) return Result(emptyMap(), complete = true)
        val all = lock.withLock {
            val version = changes.version
            val known = cached.takeIf { !refresh && cachedVersion == version }
            known?.let { Result(it, complete = true) } ?: readAll().also {
                if (it.complete) {
                    cached = it.photos
                    cachedVersion = version
                }
            }
        }
        return all.copy(photos = all.photos.filterKeys { it in cardIds })
    }

    private suspend fun readAll(): Result {
        val possessions = mutableListOf<Possession>()
        var page = 1
        var more = true
        var complete = true
        while (more) {
            val result = inventory.list(page = page, pageSize = PAGE_SIZE)
            val items = (result as? InventoryResult.Success)?.possessions?.items.orEmpty()
            possessions += items
            complete = result is InventoryResult.Success
            // The total counts possessions: done once the pages cover it, a page comes back empty, or fails.
            more = items.isNotEmpty() &&
                page.toLong() * PAGE_SIZE < (result as InventoryResult.Success).possessions.total
            page++
        }
        val photos = OwnedCard.group(possessions)
            .mapNotNull { owned -> owned.photoUrl?.let { owned.card.id to it } }
            .toMap()
        return Result(photos, complete)
    }

    private companion object {
        /** The largest page the inventory gives. */
        const val PAGE_SIZE = 50
    }
}
