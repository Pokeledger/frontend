package ca.cstjean.pokeledger.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.catalog.SharedSets
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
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
        val busy = current.isLoading || current.isRefreshing
        val failedWithoutCards = current.items.isEmpty() && current.failure != null
        when {
            loadedVersion == null || failedWithoutCards -> refresh()
            stale && current.items.isNotEmpty() && !busy -> pullToRefresh()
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
     * « Pull to refresh »: reads page 1 and the summary again while the cards stay on screen; a failure
     * keeps them and shows the error. Without cards, it is a plain [refresh].
     */
    fun pullToRefresh() {
        val current = mutableState.value
        if (current.isLoading || current.isRefreshing) return
        if (current.items.isEmpty() || current.inputError != null) {
            refresh()
            return
        }
        if (!setsLoaded) loadSets()
        loadJob?.cancel()
        val ticket = ++generation
        loadedVersion = changes.version
        mutableState.update { it.copy(isRefreshing = true, isLoadingMore = false, failure = null) }
        val request = requestFilter()
        loadSummary(ticket, request)
        loadJob = viewModelScope.launch {
            val result = repository.list(FIRST_PAGE, request)
            if (ticket != generation) return@launch
            when (result) {
                is InventoryResult.Success -> mutableState.update {
                    it.copy(
                        items = result.possessions.items,
                        isRefreshing = false,
                        page = result.possessions.page,
                        hasMore = result.possessions.hasMore
                    )
                }

                is InventoryResult.Failed -> mutableState.update {
                    it.copy(isRefreshing = false, failure = result.failure)
                }
            }
        }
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
    private fun loadSets() {
        viewModelScope.launch {
            val result = sets.get()
            if (result is SetsResult.Success) {
                setsLoaded = true
                mutableState.update { it.copy(sets = result.sets) }
            }
        }
    }

    private companion object {
        const val FIRST_PAGE = 1
        const val DEBOUNCE_MILLIS = 300L
    }
}
