package ca.cstjean.pokeledger.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.SetShelf
import ca.cstjean.pokeledger.domain.inventory.ShelvesResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One page of the inventory, whichever way it is read. */
private sealed interface InventoryPage {
    data class Cards(val items: List<Possession>, val page: Int, val hasMore: Boolean) :
        InventoryPage

    data class Shelves(val shelves: List<SetShelf>, val page: Int, val hasMore: Boolean) :
        InventoryPage

    data class Failed(val failure: RequestFailure) : InventoryPage
}

/**
 * The inventory, filtered by the server (RM-INV-12): name, rarity, finish (the extension is the view, not a
 * filter). « Par extension » reads a page of extensions at a time, « Par carte » a page of possessions. Every
 * change of filter reads page 1 again; an older answer never replaces a newer one.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // One function per filter, plus the paging.
class InventoryViewModel @Inject constructor(private val repository: InventoryRepository) :
    ViewModel() {

    private val mutableState = MutableStateFlow(InventoryUiState())
    val state: StateFlow<InventoryUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var generation = 0
    private var cardSort = InventorySort.NAME
    private var beforeQuantity = InventorySort.SET

    /** Loads the first page again (each time the tab is shown), blocking the previous pagination. */
    fun refresh() {
        load(debounce = false)
    }

    fun selectSection(section: CollectionSection) = mutableState.update {
        it.copy(section = section)
    }

    fun onNameChange(value: String) = change(debounce = true) { copy(name = value) }

    fun onRarityChange(rarity: String?) = change { copy(rarity = rarity) }

    fun onFinishChange(finish: Finish?) = change { copy(finish = finish) }

    // Ordering is not a filter: clearing the filters keeps the way the user chose to see the cards.
    fun clearFilters() = change { copy(name = "", rarity = null, finish = null) }

    /** « Par extension » (rows of extensions, the default) or « Par carte » (one by one, in the sort chosen last). */
    fun onViewChange(byCard: Boolean) =
        change { copy(sort = if (byCard) cardSort else InventorySort.SET) }

    /** The way cards are listed one by one; choosing one switches to the « Par carte » view. */
    fun onSortChange(sort: InventorySort) {
        if (sort == InventorySort.SET) return onViewChange(byCard = false)
        if (!sort.isByQuantity) cardSort = sort
        change { copy(sort = sort) }
    }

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

    private val InventorySort.isByQuantity: Boolean
        get() = this == InventorySort.QUANTITY || this == InventorySort.QUANTITY_ASC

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
                shelves = emptyList(),
                isLoading = true,
                isLoadingMore = false,
                page = 0,
                hasMore = false,
                failure = null
            )
        }
        loadJob = viewModelScope.launch {
            if (debounce) delay(DEBOUNCE_MILLIS)
            val result = fetch(FIRST_PAGE, mutableState.value.filter)
            if (ticket != generation) return@launch
            mutableState.update { it.withFirstPage(result) }
        }
    }

    fun loadMore() {
        val current = mutableState.value
        if (!current.hasMore || current.isLoadingMore || current.isLoading) return
        val ticket = generation
        mutableState.update { it.copy(isLoadingMore = true, failure = null) }
        loadJob = viewModelScope.launch {
            val result = fetch(current.page + 1, current.filter)
            if (ticket != generation) return@launch
            mutableState.update { it.withNextPage(result) }
        }
    }

    // « Par extension » asks for extensions; the other views ask for possessions.
    private suspend fun fetch(page: Int, filter: InventoryFilter): InventoryPage =
        if (filter.sort == InventorySort.SET) {
            when (val result = repository.sets(page, filter)) {
                is ShelvesResult.Success -> InventoryPage.Shelves(
                    result.shelves.items,
                    result.shelves.page,
                    result.shelves.hasMore
                )

                is ShelvesResult.Failed -> InventoryPage.Failed(result.failure)
            }
        } else {
            when (val result = repository.list(page, filter)) {
                is InventoryResult.Success -> InventoryPage.Cards(
                    result.possessions.items,
                    result.possessions.page,
                    result.possessions.hasMore
                )

                is InventoryResult.Failed -> InventoryPage.Failed(result.failure)
            }
        }

    private fun InventoryUiState.withFirstPage(page: InventoryPage) = when (page) {
        is InventoryPage.Cards -> copy(
            items = page.items,
            isLoading = false,
            isLoadingMore = false,
            page = page.page,
            hasMore = page.hasMore
        )

        is InventoryPage.Shelves -> copy(
            shelves = page.shelves,
            isLoading = false,
            isLoadingMore = false,
            page = page.page,
            hasMore = page.hasMore
        )

        is InventoryPage.Failed -> copy(isLoading = false, failure = page.failure)
    }

    private fun InventoryUiState.withNextPage(page: InventoryPage) = when (page) {
        is InventoryPage.Cards -> copy(
            items = items + page.items,
            isLoadingMore = false,
            page = page.page,
            hasMore = page.hasMore
        )

        is InventoryPage.Shelves -> copy(
            shelves = shelves + page.shelves,
            isLoadingMore = false,
            page = page.page,
            hasMore = page.hasMore
        )

        is InventoryPage.Failed -> copy(isLoadingMore = false, failure = page.failure)
    }

    private companion object {
        const val FIRST_PAGE = 1
        const val DEBOUNCE_MILLIS = 300L
    }
}
