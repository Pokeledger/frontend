package ca.cstjean.pokeledger.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityInput
import ca.cstjean.pokeledger.domain.inventory.QuantityRules
import ca.cstjean.pokeledger.domain.inventory.RemoveResult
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
        if (mutableState.value.isMutating) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.update {
                it.copy(isLoading = it.items.isEmpty(), isLoadingMore = false, failure = null)
            }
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
        if (!current.canLoadMore || loadJob?.isActive == true) return
        mutableState.update { it.copy(isLoadingMore = true, failure = null) }
        loadJob = viewModelScope.launch {
            when (val result = repository.list(current.page + 1)) {
                is InventoryResult.Success -> mutableState.update {
                    it.copy(
                        items = (it.items + result.possessions.items).distinctBy { item ->
                            item.id
                        },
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
        if (mutableState.value.isMutating) return
        mutableState.update {
            it.copy(
                editing = possession,
                quantity = possession.quantity.toString(),
                selectedFinish = possession.finish,
                quantityError = null,
                finishError = null,
                removing = null,
                removeError = null
            )
        }
    }

    fun stopEditing() {
        if (mutableState.value.isMutating) return
        mutableState.update { it.copy(editing = null, finishError = null) }
    }

    fun selectFinish(finish: Finish) {
        if (mutableState.value.isMutating) return
        mutableState.update { it.copy(selectedFinish = finish) }
    }

    fun changeQuantity(quantity: String) {
        if (mutableState.value.isMutating) return
        mutableState.update {
            it.copy(
                quantity = quantity,
                quantityError = (QuantityRules.parse(quantity) as? QuantityInput.Invalid)?.error
            )
        }
    }

    fun saveEdits() {
        val current = mutableState.value
        val editing = current.editing ?: return
        if (current.isMutating || current.finishError == FinishError.NotFound) return
        val quantity = QuantityRules.parse(current.quantity)
        val finish = current.selectedFinish
        when {
            quantity is QuantityInput.Invalid ->
                mutableState.update { it.copy(quantityError = quantity.error) }

            finish == null || finish !in editing.card.availableFinishes ->
                mutableState.update { it.copy(finishError = FinishError.NotAvailable) }

            quantity is QuantityInput.Valid -> {
                loadJob?.cancel()
                mutableState.update {
                    it.copy(isChangingFinish = true, isLoadingMore = false, finishError = null)
                }
                viewModelScope.launch {
                    val result = repository.update(editing.id, finish, quantity.value)
                    mutableState.update { it.withFinishResult(result, editing.id) }
                    if (result is ChangeFinishResult.Success ||
                        result is ChangeFinishResult.NotFound
                    ) {
                        refresh()
                    }
                }
            }
        }
    }

    fun startRemoving(possession: Possession) {
        if (mutableState.value.isMutating) return
        mutableState.update {
            it.copy(removing = possession, removeError = null, editing = null, finishError = null)
        }
    }

    fun stopRemoving() {
        if (mutableState.value.isMutating) return
        mutableState.update { it.copy(removing = null, removeError = null) }
    }

    fun confirmRemoval() {
        val current = mutableState.value
        val removing = current.removing ?: return
        if (current.isMutating || current.removeError == FinishError.NotFound) return
        loadJob?.cancel()
        mutableState.update {
            it.copy(isRemoving = true, isLoadingMore = false, removeError = null)
        }
        viewModelScope.launch {
            val result = repository.remove(removing.id)
            mutableState.update {
                when (result) {
                    RemoveResult.Success -> it.withoutItem(removing.id)
                        .copy(isRemoving = false, removing = null)

                    RemoveResult.NotFound -> it.withoutItem(removing.id)
                        .copy(isRemoving = false, removeError = FinishError.NotFound)

                    is RemoveResult.Failed ->
                        it.copy(
                            isRemoving = false,
                            removeError = FinishError.Request(result.failure)
                        )
                }
            }
            if (result !is RemoveResult.Failed) refresh()
        }
    }

    private companion object {
        const val FIRST_PAGE = 1
    }
}

private fun InventoryUiState.withoutItem(id: String) =
    copy(items = items.filterNot { it.id == id }, hasMore = false, page = 0)

private fun InventoryUiState.withFinishResult(result: ChangeFinishResult, sourceId: String) =
    when (result) {
        is ChangeFinishResult.Success -> withoutItem(sourceId).copy(
            items = items.filterNot { it.id == sourceId || it.id == result.possession.id } +
                result.possession,
            isChangingFinish = false,
            editing = null
        )

        ChangeFinishResult.NotFound ->
            withoutItem(sourceId).copy(
                isChangingFinish = false,
                finishError = FinishError.NotFound
            )

        ChangeFinishResult.FinishNotAvailable ->
            copy(isChangingFinish = false, finishError = FinishError.NotAvailable)

        ChangeFinishResult.QuantityOverflow ->
            copy(isChangingFinish = false, finishError = FinishError.Overflow)

        is ChangeFinishResult.InvalidQuantity ->
            copy(isChangingFinish = false, quantityError = result.error)

        is ChangeFinishResult.Failed ->
            copy(isChangingFinish = false, finishError = FinishError.Request(result.failure))
    }
