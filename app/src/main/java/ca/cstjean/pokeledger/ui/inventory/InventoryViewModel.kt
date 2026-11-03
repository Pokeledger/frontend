package ca.cstjean.pokeledger.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class InventoryViewModel @Inject constructor(private val repository: InventoryRepository) :
    ViewModel() {

    private val mutableState = MutableStateFlow(InventoryUiState())
    val state: StateFlow<InventoryUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null

    /** Loads the first page again. The list on screen stays until the new page arrives. */
    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.update { it.copy(isLoading = it.items.isEmpty(), failure = null) }
            when (val result = repository.list(FIRST_PAGE)) {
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
        mutableState.update { it.copy(isLoadingMore = true, failure = null) }
        loadJob = viewModelScope.launch {
            when (val result = repository.list(current.page + 1)) {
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

    fun startEditing(possession: Possession) {
        if (mutableState.value.isChangingFinish) return
        mutableState.update { it.copy(editing = possession, finishError = null) }
    }

    fun stopEditing() {
        if (mutableState.value.isChangingFinish) return
        mutableState.update { it.copy(editing = null, finishError = null) }
    }

    fun changeFinish(finish: Finish) {
        val current = mutableState.value
        val editing = current.editing ?: return
        // One request at a time; choosing the finish already held is not a change.
        if (current.isChangingFinish || finish == editing.finish) return
        mutableState.update { it.copy(isChangingFinish = true, finishError = null) }
        viewModelScope.launch {
            val result = repository.changeFinish(editing.id, finish)
            mutableState.update { it.withFinishResult(result) }
            // The result can merge two possessions: the list is read again, not patched.
            if (result is ChangeFinishResult.Success ||
                result is ChangeFinishResult.NotFound
            ) {
                refresh()
            }
        }
    }

    private fun InventoryUiState.withFinishResult(result: ChangeFinishResult) = when (result) {
        is ChangeFinishResult.Success -> copy(isChangingFinish = false, editing = null)

        ChangeFinishResult.NotFound ->
            copy(isChangingFinish = false, finishError = FinishError.NotFound)

        ChangeFinishResult.FinishNotAvailable ->
            copy(isChangingFinish = false, finishError = FinishError.NotAvailable)

        ChangeFinishResult.QuantityOverflow ->
            copy(isChangingFinish = false, finishError = FinishError.Overflow)

        is ChangeFinishResult.Failed ->
            copy(isChangingFinish = false, finishError = FinishError.Request(result.failure))
    }

    private companion object {
        const val FIRST_PAGE = 1
    }
}
