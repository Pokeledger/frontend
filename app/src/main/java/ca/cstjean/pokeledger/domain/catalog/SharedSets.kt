package ca.cstjean.pokeledger.domain.catalog

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The extensions of the catalog, read once for the screens that share them (the Inventaire and Doubles
 * tabs): `GET /sets` is sent again only while it has not succeeded.
 */
@Singleton
class SharedSets @Inject constructor(private val catalog: CatalogRepository) {
    private val mutex = Mutex()
    private var cached: List<CardSet>? = null

    suspend fun get(): SetsResult = mutex.withLock {
        cached?.let { SetsResult.Success(it) }
            ?: catalog.sets().also { if (it is SetsResult.Success) cached = it.sets }
    }
}
