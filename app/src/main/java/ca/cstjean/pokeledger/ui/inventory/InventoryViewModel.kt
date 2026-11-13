package ca.cstjean.pokeledger.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.catalog.SharedSets
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityFilter
import ca.cstjean.pokeledger.domain.inventory.SetShelf
import ca.cstjean.pokeledger.domain.inventory.ShelfSort
import ca.cstjean.pokeledger.domain.inventory.ShelvesResult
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

/**
 * The Inventaire tab: every possession, with the quantity filter. « Par extension » (the default) lists a page
 * of extensions at a time, « Par carte » a page of possessions, in the order chosen.
 */
@HiltViewModel
class InventoryViewModel @Inject constructor(
    repository: InventoryRepository,
    sets: SharedSets,
    changes: InventoryChanges
) : CollectionListViewModel(
    repository,
    sets,
    changes,
    fixedQuantity = null,
    withSummary = false,
    withShelves = true
)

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
    withSummary = true,
    withShelves = false
)

/** One page of a list, whichever way it is read: possessions (one by one) or extensions (« Par extension »). */
private sealed interface ListPage {
    data class Cards(val items: List<Possession>, val page: Int, val hasMore: Boolean) : ListPage

    data class Shelves(val shelves: List<SetShelf>, val page: Int, val hasMore: Boolean) : ListPage

    data class Failed(val failure: RequestFailure) : ListPage
}

/**
 * A list of the Collection, filtered and sorted by the server (RM-INV-12, Q15). Every change of criteria
 * reads page 1 again; an older answer never replaces a newer one. An invalid search text sends nothing.
 * [fixedQuantity] is added to every request (and hides the quantity filter of the user). With [withShelves]
 * (the Inventaire tab), the default order is « Par extension », which reads extensions instead of possessions.
 */
@Suppress("TooManyFunctions", "LongParameterList") // One function per control; one source per list.
abstract class CollectionListViewModel(
    private val repository: InventoryRepository,
    private val sets: SharedSets,
    private val changes: InventoryChanges,
    private val fixedQuantity: QuantityFilter?,
    private val withSummary: Boolean,
    private val withShelves: Boolean
) : ViewModel() {

    private val mutableState = MutableStateFlow(
        InventoryUiState(
            filter = InventoryFilter(
                sort = if (withShelves) InventorySort.SET else InventorySort.NAME
            ),
            hasShelves = withShelves
        )
    )
    val state: StateFlow<InventoryUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var summaryJob: Job? = null
    private var generation = 0
    private var setsLoaded = false

    // « Par carte »: the sort used last, and the view the user had before ordering by quantity.
    private var cardSort = InventorySort.NAME
    private var beforeQuantity = InventorySort.SET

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
        val failedWithoutCards = current.isEmptyList && current.failure != null
        when {
            loadedVersion == null || failedWithoutCards -> refresh()

            // A refresh still running started before the change: it is restarted, the cards stay.
            stale && !current.isEmptyList && !current.isLoading -> pullToRefresh(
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
        if (!setsLoaded && !withShelves && fixedQuantity == null) loadSets()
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
        // « Par extension » reads its first page again; the pages of cards are read again one by one.
        if (current.isEmptyList || current.isByExtension || current.inputError != null) {
            refresh()
            return
        }
        if (!withShelves && (setsLoaded || fixedQuantity == null)) loadSets(force = true)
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

    fun onPokemonChange(pokemon: Int?) = change { copy(pokemon = pokemon) }

    /** Shows or hides the filters of the Inventaire tab; nothing is read again. */
    fun toggleFilters() {
        mutableState.update { it.copy(filtersOpen = !it.filtersOpen) }
    }

    fun onQuantityChange(quantity: QuantityFilter?) = change { copy(quantity = quantity) }

    /**
     * The way the cards are listed. In the Inventaire tab, [InventorySort.SET] is « Par extension » and the
     * others list the cards one by one: choosing one switches to « Par carte ».
     */
    fun onSortChange(sort: InventorySort) {
        if (withShelves) {
            if (sort == InventorySort.SET) return onViewChange(byCard = false)
            if (!sort.isByQuantity) cardSort = sort
        }
        change { copy(sort = sort) }
    }

    /** « Par extension » (rows of extensions, the default) or « Par carte » (one by one, in the sort chosen last). */
    fun onViewChange(byCard: Boolean) =
        change { copy(sort = if (byCard) cardSort else InventorySort.SET) }

    /**
     * The cards in order of copies owned: [InventorySort.QUANTITY] most first, [InventorySort.QUANTITY_ASC] fewest
     * first. It orders cards one by one, so it switches to the « Par carte » view; null gives back the view and
     * the sort the user had before.
     */
    fun onQuantityOrderChange(order: InventorySort?) {
        val current = mutableState.value.filter.sort
        if (order == null) {
            if (current.isByQuantity) change { copy(sort = beforeQuantity) }
            return
        }
        if (!current.isByQuantity) beforeQuantity = current
        change { copy(sort = order) }
    }

    /** « Par extension »: the extensions by name (null, the default), or by how many cards are owned of them. */
    fun onShelfSortChange(order: ShelfSort?) = change { copy(shelfSort = order ?: ShelfSort.NAME) }

    private val InventorySort.isByQuantity: Boolean
        get() = this == InventorySort.QUANTITY || this == InventorySort.QUANTITY_ASC

    /** Clears the text and every filter; the order and the search field stay. */
    fun clearFilters() = change {
        InventoryFilter(field = field, sort = sort, shelfSort = shelfSort)
    }

    private fun change(debounce: Boolean = false, edit: InventoryFilter.() -> InventoryFilter) {
        val filter = mutableState.value.filter.edit()
        if (filter == mutableState.value.filter) return
        mutableState.update {
            val sameView = (filter.sort == InventorySort.SET) == it.isByExtension || !withShelves
            it.copy(
                filter = filter,
                items = if (sameView) it.items else emptyList(),
                shelves = if (sameView) it.shelves else emptyList()
            )
        }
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
                items = if (error == null) it.items else emptyList(),
                shelves = if (error == null) it.shelves else emptyList(),
                isLoading = error == null,
                isRefreshing = false,
                isLoadingMore = false,
                page = 0,
                hasMore = false,
                failure = null,
                inputError = error,
                summary = null,
                summaryFailed = false,
                summaryLoading = false
            )
        }
        if (error != null) return
        val request = requestFilter()
        loadJob = viewModelScope.launch {
            if (debounce) delay(DEBOUNCE_MILLIS)
            if (ticket != generation) return@launch
            loadSummary(ticket, request)
            val result = fetch(FIRST_PAGE, request)
            if (ticket != generation) return@launch
            mutableState.update { it.withFirstPage(result) }
        }
    }

    // « Par extension » asks for extensions; the other views ask for possessions.
    private suspend fun fetch(page: Int, request: InventoryFilter): ListPage =
        if (withShelves && request.sort == InventorySort.SET) {
            when (val result = repository.sets(page, request)) {
                is ShelvesResult.Success -> ListPage.Shelves(
                    result.shelves.items,
                    result.shelves.page,
                    result.shelves.hasMore
                )

                is ShelvesResult.Failed -> ListPage.Failed(result.failure)
            }
        } else {
            when (val result = repository.list(page, request)) {
                is InventoryResult.Success -> ListPage.Cards(
                    result.possessions.items,
                    result.possessions.page,
                    result.possessions.hasMore
                )

                is InventoryResult.Failed -> ListPage.Failed(result.failure)
            }
        }

    private fun InventoryUiState.withFirstPage(page: ListPage) = when (page) {
        is ListPage.Cards -> copy(
            items = page.items,
            isLoading = false,
            page = page.page,
            hasMore = page.hasMore
        )

        is ListPage.Shelves -> copy(
            shelves = page.shelves,
            isLoading = false,
            page = page.page,
            hasMore = page.hasMore
        )

        is ListPage.Failed -> copy(isLoading = false, failure = page.failure)
    }

    private fun InventoryUiState.withNextPage(page: ListPage) = when (page) {
        is ListPage.Cards -> copy(
            items = items + page.items,
            isLoadingMore = false,
            page = page.page,
            hasMore = page.hasMore
        )

        is ListPage.Shelves -> copy(
            shelves = shelves + page.shelves,
            isLoadingMore = false,
            page = page.page,
            hasMore = page.hasMore
        )

        is ListPage.Failed -> copy(isLoadingMore = false, failure = page.failure)
    }

    // In parallel with page 1; it never blocks the list. Its failure is shown apart from the list.
    private fun loadSummary(ticket: Int, request: InventoryFilter) {
        if (!withSummary) return
        summaryJob?.cancel()
        mutableState.update { it.copy(summaryLoading = true) }
        summaryJob = viewModelScope.launch {
            val result = repository.summary(request)
            if (ticket != generation) return@launch
            mutableState.update {
                when (result) {
                    is SummaryResult.Success ->
                        it.copy(
                            summary = result.summary,
                            summaryFailed = false,
                            summaryLoading = false
                        )

                    is SummaryResult.Failed -> it.copy(
                        summary = null,
                        summaryFailed = true,
                        summaryLoading = false
                    )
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
            val result = fetch(current.page + 1, request)
            if (ticket != generation) return@launch
            mutableState.update { it.withNextPage(result) }
        }
    }

    // The extension filter works without them: it is only empty until they arrive.
    // A forced read (a pull) that fails keeps the extensions already shown.

    /** Doubles need extensions only when their extension filter is opened. */
    fun requestSets() {
        if (!setsLoaded && !mutableState.value.setsLoading) loadSets()
    }

    private fun loadSets(force: Boolean = false) {
        mutableState.update { it.copy(setsLoading = true) }
        viewModelScope.launch {
            val result = sets.get(force)
            mutableState.update { it.copy(setsLoading = false) }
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
