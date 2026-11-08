package ca.cstjean.pokeledger.domain.inventory

import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Counts the changes of the inventory asked by this app (addition, edit, change of finish, removal), even
 * when their answer was lost or refused: the server may have applied them. A list loaded before the last
 * change is stale. Changes made on another phone are not counted: « tirer pour rafraîchir » reads them.
 */
@Singleton
class InventoryChanges @Inject constructor() {
    private val counter = AtomicLong()

    val version: Long get() = counter.get()

    fun changed() {
        counter.incrementAndGet()
    }
}
