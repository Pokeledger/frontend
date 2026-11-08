package ca.cstjean.pokeledger.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.catalog.SharedSets
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityFilter
import ca.cstjean.pokeledger.domain.inventory.SummaryResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The Inventaire tab: every possession, with the quantity filter. */
@HiltViewModel
class InventoryViewModel @Inject constructor(
    repository: InventoryRepository,
    sets: SharedSets,
    changes: InventoryChanges
) : CollectionListViewModel(repository, sets, changes, fixedQuantity = null, withSummary = false)

/**
 * The Doubles tab: the possessions that have a duplicate, i.e. at least 2 copies of one card in one
 * finish (Q7), counted and filtered by the server. Its criteria are its own; its summary follows them.
 */
@HiltViewModel
class DuplicatesViewModel @Inject constructor(
    repository: InventoryRepository,
    sets: SharedSets,
    changes: InventoryChanges
) : CollectionListViewModel(
    repository,
    sets,
    changes,
    fixedQuantity = QuantityFilter.DUPLICATES,
    withSummary = true
)

/**
 * A list of the Collection, filtered and sorted by the server (RM-INV-12, Q15). Every change of criteria
 * reads page 1 again; an older answer never replaces a newer one. An invalid search text sends nothing.
 * [fixedQuantity] is added to every request (and hides the quantity filter of the user).
 */
@Suppress("TooManyFunctions") // One function per control of the screen.
abstract class CollectionListViewModel(
    private val repository: InventoryRepository,
    private val sets: SharedSets,
    private val changes: InventoryChanges,
    private val fixedQuantity: QuantityFilter?,
    private val withSummary: Boolean
) : ViewModel() {

    private val mutableState = MutableStateFlow(InventoryUiState())
    val state: StateFlow<InventoryUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var summaryJob: Job? = null
    private var generation = 0
    private var setsLoaded = false

    // Version of the inventory changes when the list was asked; null before the first load.
    private var loadedVersion: Long? = null

    /**
     * The tab is shown (again): the first time, after a change of the inventory made in this app, or after
     * a failure without cards, the list is read again. Otherwise the pages loaded and the scroll position
     * stay, such as when coming back from a card; changes made on another phone need a pull.
     */
    fun onShown() {
        val current = mutableState.value
        val stale = loadedVersion != changes.version
        val failedWithoutCards = current.items.isEmpty() && current.failure != null
        when {
            loadedVersion == null || failedWithoutCards -> refresh()

            // A refresh still running started before the change: it is restarted, the cards stay.
            stale && current.items.isNotEmpty() && !current.isLoading -> pullToRefresh(
                restart = true
            )

            stale -> refresh()
        }
    }

    /** Remembers where the grid of the list [listId] was, to come back to it. */
    fun saveScroll(listId: Int, index: Int, offset: Int) {
        mutableState.update { it.copy(scroll = GridScroll(listId, index, offset)) }
    }

    /** Loads the first page again, blocking the previous pagination (« Réessayer »). */
    fun refresh() {
        if (!setsLoaded) loadSets()
        load(debounce = false)
    }

    /**
     * « Pull to refresh », or the list shown again after a change made in the app: reads again the pages
     * already loaded, up to [MAX_RELOADED] possessions (in pages of [RELOAD_PAGE_SIZE], so at most
     * [MAX_RELOAD_REQUESTS] requests), and the summary, while the cards stay on screen: the pages and the
     * scroll position stay. Beyond [MAX_RELOADED], « Voir la suite » reads the rest again. A failure keeps
     * the cards and shows the error. Without cards, it is a plain [refresh]. A pull also reads the
     * extensions again. A pull while one runs is ignored, unless [restart] (a change made meanwhile).
     */
    fun pullToRefresh(restart: Boolean = false) {
        val current = mutableState.value
        if (current.isLoading || (current.isRefreshing && !restart)) return
        if (current.items.isEmpty() || current.inputError != null) {
            refresh()
            return
        }
        loadSets(force = true)
        loadJob?.cancel()
        val ticket = ++generation
        loadedVersion = changes.version
        mutableState.update { it.copy(isRefreshing = true, isLoadingMore = false, failure = null) }
        val request = requestFilter()
        loadSummary(ticket, request)
        val wanted = (current.page.coerceAtLeast(FIRST_PAGE) * PagedResult.PAGE_SIZE)
            .coerceAtMost(MAX_RELOADED)
        loadJob = viewModelScope.launch {
            val result = reload(request, wanted)
            if (ticket != generation) return@launch
            when (result) {
                is InventoryResult.Success -> mutableState.update {
                    val items = result.possessions.items
                    it.copy(
                        items = items,
                        isRefreshing = false,
                        page = ceil(items.size, PagedResult.PAGE_SIZE).coerceAtLeast(FIRST_PAGE),
                        hasMore = items.size < result.possessions.total
                    )
                }

                is InventoryResult.Failed -> mutableState.update {
                    it.copy(isRefreshing = false, failure = result.failure)
                }
            }
        }
    }

    // The first [wanted] possessions, in as few requests as the contract allows; the total is the last one.
    private suspend fun reload(request: InventoryFilter, wanted: Int): InventoryResult {
        val items = mutableListOf<Possession>()
        var total = 0
        var chunk = FIRST_PAGE
        while (items.size < wanted) {
            when (val result = repository.list(chunk, request, RELOAD_PAGE_SIZE)) {
                is InventoryResult.Failed -> return result

                is InventoryResult.Success -> {
                    items += result.possessions.items
                    total = result.possessions.total
                    if (result.possessions.items.size < RELOAD_PAGE_SIZE) break
                }
            }
            chunk++
        }
        return InventoryResult.Success(PagedResult(items.take(wanted), FIRST_PAGE, total))
    }

    fun onTextChange(value: String) = change(debounce = true) { copy(text = value) }

    fun onFieldChange(field: SearchField) = change { copy(field = field) }

    fun onSetChange(setId: String?) = change { copy(setId = setId) }

    fun onRarityChange(rarity: String?) = change { copy(rarity = rarity) }

    fun onFinishChange(finish: Finish?) = change { copy(finish = finish) }

    fun onQuantityChange(quantity: QuantityFilter?) = change { copy(quantity = quantity) }

    fun onSortChange(sort: InventorySort) = change { copy(sort = sort) }

    /** Clears the text and every filter; the order and the search field stay. */
    fun clearFilters() = change { InventoryFilter(field = field, sort = sort) }

    private fun change(debounce: Boolean = false, edit: InventoryFilter.() -> InventoryFilter) {
        mutableState.update { it.copy(filter = it.filter.edit()) }
        load(debounce)
    }

    private fun requestFilter(): InventoryFilter {
        val filter = mutableState.value.filter
        return if (fixedQuantity == null) filter else filter.copy(quantity = fixedQuantity)
    }

    private fun load(debounce: Boolean) {
        loadJob?.cancel()
        summaryJob?.cancel()
        val ticket = ++generation
        loadedVersion = changes.version
        val error = mutableState.value.filter.validate()
        mutableState.update {
            it.copy(
                listId = it.listId + 1,
                items = emptyList(),
                isLoading = error == null,
                isRefreshing = false,
                isLoadingMore = false,
                page = 0,
                hasMore = false,
                failure = null,
                inputError = error,
                summary = null,
                summaryFailed = false
            )
        }
        if (error != null) return
        val request = requestFilter()
        loadJob = viewModelScope.launch {
            if (debounce) delay(DEBOUNCE_MILLIS)
            if (ticket != generation) return@launch
            loadSummary(ticket, request)
            val result = repository.list(FIRST_PAGE, request)
            if (ticket != generation) return@launch
            when (result) {
                is InventoryResult.Success -> mutableState.update {
                    it.copy(
                        items = result.possessions.items,
                        isLoading = false,
                        page = result.possessions.page,
                        hasMore = result.possessions.hasMore
                    )
                }

                is InventoryResult.Failed -> mutableState.update {
                    it.copy(isLoading = false, failure = result.failure)
                }
            }
        }
    }

    // In parallel with page 1; it never blocks the list. Its failure is shown apart from the list.
    private fun loadSummary(ticket: Int, request: InventoryFilter) {
        if (!withSummary) return
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            val result = repository.summary(request)
            if (ticket != generation) return@launch
            mutableState.update {
                when (result) {
                    is SummaryResult.Success ->
                        it.copy(summary = result.summary, summaryFailed = false)

                    is SummaryResult.Failed -> it.copy(summary = null, summaryFailed = true)
                }
            }
        }
    }

    fun loadMore() {
        val current = mutableState.value
        val busy = current.isLoadingMore || current.isLoading || current.isRefreshing
        if (!current.hasMore || busy) return
        val ticket = generation
        val request = requestFilter()
        mutableState.update { it.copy(isLoadingMore = true, failure = null) }
        loadJob = viewModelScope.launch {
            val result = repository.list(current.page + 1, request)
            if (ticket != generation) return@launch
            when (result) {
                is InventoryResult.Success -> mutableState.update {
                    it.copy(
                        items = it.items + result.possessions.items,
                        isLoadingMore = false,
                        page = result.possessions.page,
                        hasMore = result.possessions.hasMore
                    )
                }

                is InventoryResult.Failed -> mutableState.update {
                    it.copy(isLoadingMore = false, failure = result.failure)
                }
            }
        }
    }

    // The extension filter works without them: it is only empty until they arrive.
    // A forced read (a pull) that fails keeps the extensions already shown.
    private fun loadSets(force: Boolean = false) {
        viewModelScope.launch {
            val result = sets.get(force)
            if (result is SetsResult.Success) {
                setsLoaded = true
                mutableState.update { it.copy(sets = result.sets) }
            }
        }
    }

    private companion object {
        const val FIRST_PAGE = 1

        /** Largest page of the contract: the fewest requests to read the loaded pages again. */
        const val RELOAD_PAGE_SIZE = 50

        /**
         * At most 5 requests per refresh: on 10 000 cards scrolled to the end, reading everything again
         * would chain 200 requests (and risk `429`).
         */
        const val MAX_RELOAD_REQUESTS = 5

        // Whole pages of PAGE_SIZE, so that « Voir la suite » goes on without skipping a possession.
        const val MAX_RELOADED =
            MAX_RELOAD_REQUESTS * RELOAD_PAGE_SIZE / PagedResult.PAGE_SIZE * PagedResult.PAGE_SIZE
        const val DEBOUNCE_MILLIS = 300L

        fun ceil(value: Int, divisor: Int) = (value + divisor - 1) / divisor
    }
}
