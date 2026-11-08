package ca.cstjean.pokeledger.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State of the screen of one extension: every card the account owns of it, a page at a time. */
data class SetInventoryUiState(
    val setKey: String? = null,
    /** Null for the personal cards, which belong to no extension. */
    val setName: String? = null,
    val items: List<Possession> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val failure: RequestFailure? = null,
    val page: Int = 0,
    val hasMore: Boolean = false
) {
    val cards: List<OwnedCard> get() = OwnedCard.group(items)
}

/**
 * All the cards owned of one extension (what opens when the name of an extension is pressed in « Par
 * extension »). The server gives them by number, a page at a time; they are read again each time the screen is
 * shown.
 */
@HiltViewModel
class SetInventoryViewModel @Inject constructor(private val repository: InventoryRepository) :
    ViewModel() {

    private val mutableState = MutableStateFlow(SetInventoryUiState())
    val state: StateFlow<SetInventoryUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var generation = 0

    /** Shows extension [key] ([name] null for the personal cards); another extension starts from blank. */
    fun open(key: String, name: String?) {
        if (mutableState.value.setKey != key) {
            mutableState.value = SetInventoryUiState(setKey = key, setName = name)
        }
        load()
    }

    fun retry() = load()

    private fun load() {
        val key = mutableState.value.setKey ?: return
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
            val result = repository.list(
                FIRST_PAGE,
                InventoryFilter(setId = key, sort = InventorySort.SET)
            )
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

    fun loadMore() {
        val current = mutableState.value
        val key = current.setKey ?: return
        if (!current.hasMore || current.isLoadingMore || current.isLoading) return
        val ticket = generation
        mutableState.update { it.copy(isLoadingMore = true, failure = null) }
        loadJob = viewModelScope.launch {
            val result = repository.list(
                current.page + 1,
                InventoryFilter(setId = key, sort = InventorySort.SET)
            )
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

    private companion object {
        const val FIRST_PAGE = 1
    }
}
