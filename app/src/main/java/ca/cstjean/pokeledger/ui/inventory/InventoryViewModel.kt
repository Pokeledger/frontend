package ca.cstjean.pokeledger.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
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
 * The inventory, filtered by the server (RM-INV-12): name, extension, rarity, finish. Every change of filter
 * reads page 1 again; an older answer never replaces a newer one.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // One function per filter, plus the paging.
class InventoryViewModel @Inject constructor(
    private val repository: InventoryRepository,
    private val catalog: CatalogRepository
) : ViewModel() {

    private val mutableState = MutableStateFlow(InventoryUiState())
    val state: StateFlow<InventoryUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var generation = 0
    private var setsLoaded = false
    private var cardSort = InventorySort.NAME

    /** Loads the first page again (each time the tab is shown), blocking the previous pagination. */
    fun refresh() {
        if (!setsLoaded) loadSets()
        load(debounce = false)
    }

    fun selectSection(section: CollectionSection) = mutableState.update {
        it.copy(section = section)
    }

    fun onNameChange(value: String) = change(debounce = true) { copy(name = value) }

    fun onSetChange(setId: String?) = change { copy(setId = setId) }

    fun onRarityChange(rarity: String?) = change { copy(rarity = rarity) }

    fun onFinishChange(finish: Finish?) = change { copy(finish = finish) }

    // Ordering is not a filter: clearing the filters keeps the way the user chose to see the cards.
    fun clearFilters() = change { copy(name = "", setId = null, rarity = null, finish = null) }

    /** « Par extension » (grouped, the default) or « Par carte » (one by one, in the sort chosen last). */
    fun onViewChange(byCard: Boolean) =
        change { copy(sort = if (byCard) cardSort else InventorySort.SET) }

    /** The way cards are listed one by one; choosing one switches to the « Par carte » view. */
    fun onSortChange(sort: InventorySort) {
        if (sort == InventorySort.SET) return onViewChange(byCard = false)
        cardSort = sort
        change { copy(sort = sort) }
    }

    private fun change(debounce: Boolean = false, edit: InventoryFilter.() -> InventoryFilter) {
        mutableState.update { it.copy(filter = it.filter.edit()) }
        load(debounce)
    }

    private fun load(debounce: Boolean) {
        loadJob?.cancel()
        val ticket = ++generation
        mutableState.update {
            it.copy(
                items = emptyList(),
                isLoading = true,
                isLoadingMore = false,
                page = 0,
                hasMore = false,
                failure = null
            )
        }
        loadJob = viewModelScope.launch {
            if (debounce) delay(DEBOUNCE_MILLIS)
            val result = repository.list(FIRST_PAGE, mutableState.value.filter)
            if (ticket != generation) return@launch
            when (result) {
                is InventoryResult.Success -> mutableState.update {
                    it.copy(
                        items = result.possessions.items,
                        isLoading = false,
                        isLoadingMore = false,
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

    fun loadMore() {
        val current = mutableState.value
        if (!current.hasMore || current.isLoadingMore || current.isLoading) return
        val ticket = generation
        mutableState.update { it.copy(isLoadingMore = true, failure = null) }
        loadJob = viewModelScope.launch {
            val result = repository.list(current.page + 1, current.filter)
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
            val result = catalog.sets()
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
