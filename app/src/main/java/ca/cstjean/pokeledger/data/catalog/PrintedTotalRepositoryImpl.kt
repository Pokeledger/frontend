package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.PrintedTotalRepository
import ca.cstjean.pokeledger.domain.catalog.PrintedTotalRepository.Companion.SHINY_VAULT_RARITIES
import ca.cstjean.pokeledger.domain.catalog.wantsPrintedTotal
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Counts each printed total with the catalogue search of Core, which answers a `total` even for one card a page:
 * `secret=false` for the extension, less the same count for each shiny vault rarity. Three small reads per
 * extension, at most [PARALLEL_SETS] extensions at once, once per run of the app. A failed count is not kept:
 * it is retried the next time a card of that extension is shown. A count of zero or less is no total.
 */
@Singleton
class PrintedTotalRepositoryImpl internal constructor(
    private val catalog: CatalogApi,
    private val scope: CoroutineScope
) : PrintedTotalRepository {
    @Inject
    constructor(
        catalog: CatalogApi
    ) : this(catalog, CoroutineScope(SupervisorJob() + Dispatchers.IO))

    private val known = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val started = mutableSetOf<String>()
    private val permits = Semaphore(PARALLEL_SETS)

    private val knownByName = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val startedNames = mutableSetOf<String>()

    override val totals: StateFlow<Map<String, Int>> = known.asStateFlow()
    override val totalsByName: StateFlow<Map<String, Int>> = knownByName.asStateFlow()

    override fun request(card: CatalogCard) {
        val setId = card.setId?.takeIf { card.wantsPrintedTotal() } ?: return
        val first = synchronized(started) { started.add(setId) }
        if (!first) return
        scope.launch {
            val total = permits.withPermit { runCatching { count(setId) }.getOrNull() }
            if (total != null && total > 0) {
                known.update { it + (setId to total) }
            } else {
                // Unknown: nothing shown, and the next card of this extension asks again.
                synchronized(started) { started.remove(setId) }
            }
        }
    }

    override fun requestByName(setName: String) {
        if (!wantsPrintedTotal(setName, "1")) return
        val first = synchronized(startedNames) { startedNames.add(setName) }
        if (!first) return
        scope.launch {
            val total = permits.withPermit {
                runCatching {
                    setIdNamed(setName)?.let { setId -> known.value[setId] ?: count(setId) }
                }.getOrNull()
            }
            if (total != null && total > 0) {
                knownByName.update { it + (setName to total) }
            } else {
                synchronized(startedNames) { startedNames.remove(setName) }
            }
        }
    }

    /** The id of the only extension named exactly [name]; none, or several, is no id. */
    private suspend fun setIdNamed(name: String): String? {
        val response = catalog.sets(name, null)
        val sets = response.body()?.items?.takeIf { response.isSuccessful } ?: return null
        return sets.filter { it.name == name }.singleOrNull()?.id
    }

    private suspend fun count(setId: String): Int? = coroutineScope {
        val reads = (listOf<String?>(null) + SHINY_VAULT_RARITIES).map { rarity ->
            async { countOf(setId, rarity) }
        }
        val counts = reads.awaitAll().map { it ?: return@coroutineScope null }
        counts.first() - counts.drop(1).sum()
    }

    private suspend fun countOf(setId: String, rarity: String?): Int? {
        val response = catalog.cards(
            setId = setId,
            rarity = rarity,
            page = 1,
            pageSize = 1,
            secret = false
        )
        return response.body()?.total?.takeIf { response.isSuccessful }
    }

    private companion object {
        const val PARALLEL_SETS = 3
    }
}
