package ca.cstjean.pokeledger.domain.catalog

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The extensions of the catalog, read once for the screens that share them (the Inventaire and Doubles
 * tabs): `GET /sets` is sent again while it has not succeeded, or when [get] is called with `force` (a
 * pull to refresh), so that a new extension of the server appears without restarting the app.
 */
@Singleton
class SharedSets @Inject constructor(private val catalog: CatalogRepository) {
    private val mutex = Mutex()
    private var cached: List<CardSet>? = null

    suspend fun get(force: Boolean = false): SetsResult = mutex.withLock {
        cached?.takeUnless { force }?.let { SetsResult.Success(it) }
            ?: catalog.sets().also { if (it is SetsResult.Success) cached = it.sets }
    }
}
