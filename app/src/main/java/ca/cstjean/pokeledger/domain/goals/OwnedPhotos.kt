package ca.cstjean.pokeledger.domain.goals

import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The photos of the user's own copies, for the cards a goal shows as acquired (P2A26E1-152): a goal only
 * knows its cards, the photos belong to the possessions of the inventory. The inventory is read a page of
 * [PAGE_SIZE] at a time and each card gets the photo the inventory grid shows ([OwnedCard.photoUrl]: the copy
 * chosen to show it, otherwise holo, reverse, then normal). A card without a photo has no entry: its catalog
 * picture stays; nothing is invented.
 *
 * A complete reading is kept for [MAX_AGE_MILLIS] at most, and only while the inventory does not change in this
 * app ([InventoryChanges], photos included), so showing the goals again reads nothing; [refresh] (a pull) reads
 * it again, for the changes made on another phone. The photo URLs may be signed for a limited time
 * (docs/api/inventory.md): an old reading is never served past that age.
 *
 * Not a singleton: each owner (the goals ViewModels, made per session) gets its own copy, so the photos of an
 * account never reach the next account signed in on the phone — a photo is private (docs/api/inventory.md).
 */
class OwnedPhotos internal constructor(
    private val inventory: InventoryRepository,
    private val changes: InventoryChanges,
    /** A clock in milliseconds that only goes forward (not the wall clock, which the user may change). */
    private val now: () -> Long
) {
    @Inject
    constructor(inventory: InventoryRepository, changes: InventoryChanges) :
        this(inventory, changes, { System.nanoTime() / NANOS_PER_MILLI })

    /** What was read, and whether every page was: a partial reading keeps what is known, never all of it. */
    data class Result(val photos: Map<String, String>, val complete: Boolean)

    private val lock = Mutex()
    private var cached: Map<String, String>? = null
    private var cachedVersion: Long? = null
    private var cachedAt = 0L

    /** The photo of each card of [cardIds] that has one, by card id; nothing is read when [cardIds] is empty. */
    suspend fun of(cardIds: Set<String>, refresh: Boolean = false): Result {
        if (cardIds.isEmpty()) return Result(emptyMap(), complete = true)
        val all = lock.withLock {
            val version = changes.version
            val start = now()
            val fresh = start - cachedAt < MAX_AGE_MILLIS
            val known = cached.takeIf { !refresh && cachedVersion == version && fresh }
            known?.let { Result(it, complete = true) } ?: readAll().also {
                if (it.complete) {
                    cached = it.photos
                    cachedVersion = version
                    // The time before the reading: its first URLs were signed then, not when the last page came.
                    cachedAt = start
                }
            }
        }
        return all.copy(photos = all.photos.filterKeys { it in cardIds })
    }

    private suspend fun readAll(): Result = coroutineScope {
        val first = inventory.list(page = 1, pageSize = PAGE_SIZE)
        val initial = (first as? InventoryResult.Success)?.possessions
            ?: return@coroutineScope Result(emptyMap(), complete = false)
        val possessions = initial.items.toMutableList()
        var complete = initial.total == 0 || initial.items.isNotEmpty()
        val pages = (initial.total.toLong() + PAGE_SIZE - 1) / PAGE_SIZE
        for (batch in (2..pages.toInt()).chunked(CONCURRENT_READS)) {
            if (!complete) break
            val results = batch.map { page ->
                async { inventory.list(page = page, pageSize = PAGE_SIZE) }
            }.awaitAll()
            results.forEach { result ->
                val next = (result as? InventoryResult.Success)?.possessions
                complete = complete && next != null && next.total == initial.total &&
                    next.items.isNotEmpty()
                possessions += next?.items.orEmpty()
            }
        }
        complete = complete && possessions.size == initial.total &&
            possessions.map { it.id }.toSet().size == initial.total
        val photos = OwnedCard.group(possessions)
            .mapNotNull { owned -> owned.photoUrl?.let { owned.card.id to it } }
            .toMap()
        Result(photos, complete)
    }

    private companion object {
        /** The largest page the inventory gives. */
        const val PAGE_SIZE = 50
        const val CONCURRENT_READS = 4

        /**
         * How long a reading is kept. The life of a signed photo URL is not set by the backend yet
         * (P2A26E1-148): this value must stay below it, to review once it is known.
         */
        const val MAX_AGE_MILLIS = 5 * 60 * 1000L

        const val NANOS_PER_MILLI = 1_000_000L
    }
}
