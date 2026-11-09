package ca.cstjean.pokeledger.ui.card

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.CardResult
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityError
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

/** Why a finish change did not happen; the dialog stays open so the user can pick another finish. */
sealed interface FinishError {
    data object NotAvailable : FinishError

    data object NotFound : FinishError

    data object Overflow : FinishError

    data class Request(val failure: RequestFailure) : FinishError
}

/** State of the card detail. [owned] is null until the possessions were read. */
data class CardDetailUiState(
    val card: CatalogCard? = null,
    val owned: OwnedCard? = null,
    val isLoading: Boolean = true,
    val failure: RequestFailure? = null,
    val notFound: Boolean = false,
    val editing: Possession? = null,
    val quantity: String = "",
    val selectedFinish: Finish? = null,
    val quantityError: QuantityError? = null,
    val isChangingFinish: Boolean = false,
    val finishError: FinishError? = null,
    val removing: Possession? = null,
    val isRemoving: Boolean = false,
    val removeError: FinishError? = null
) {
    val isMutating: Boolean get() = isChangingFinish || isRemoving
}

/**
 * « Fiche de la carte »: the card, and what the account owns of it, in every finish (read from the
 * server, never kept locally). The finish of each possession can be changed here (RM-INV-05).
 */
@HiltViewModel
@Suppress("TooManyFunctions") // Card loading and the two mutation forms share one screen state.
class CardDetailViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val inventory: InventoryRepository
) : ViewModel() {

    private val mutableState = MutableStateFlow(CardDetailUiState())
    val state: StateFlow<CardDetailUiState> = mutableState.asStateFlow()

    private var cardId: String? = null
    private var loadJob: Job? = null
    private var generation = 0

    /**
     * Shows [id]. [known] is the card when the caller has it (a personal card is not in the catalog);
     * otherwise it is read from the possessions, then from the catalog. Opening the same card again (back
     * from an addition) reads its possessions again.
     */
    fun open(id: String, known: CatalogCard?) {
        if (mutableState.value.isMutating) return
        if (cardId != id) mutableState.value = CardDetailUiState()
        cardId = id
        mutableState.update { it.copy(card = known ?: it.card) }
        refresh()
    }

    /** Reads the possessions again (after an addition, for example). */
    fun refresh() {
        reload(preserveOwned = false)
    }

    private fun reload(preserveOwned: Boolean) {
        val id = cardId ?: return
        if (mutableState.value.isMutating) return
        loadJob?.cancel()
        val ticket = ++generation
        mutableState.update {
            it.copy(
                owned = it.owned.takeIf { preserveOwned },
                isLoading = true,
                failure = null,
                notFound = false
            )
        }
        loadJob = viewModelScope.launch {
            val possessions = possessionsOf(id, ticket)
            if (possessions == null) return@launch
            val card =
                possessions.firstOrNull()?.card ?: mutableState.value.card ?: fetch(id, ticket)
            if (card == null || ticket != generation) return@launch
            mutableState.update {
                it.copy(
                    card = card,
                    owned = OwnedCard(card, possessions.sortedBy { p -> p.finish.ordinal }),
                    isLoading = false
                )
            }
        }
    }

    // Every page of the possessions of this card (three finishes at most, so one page in practice).
    @Suppress("ReturnCount") // Stale reads and failures must exit before applying any possessions.
    private suspend fun possessionsOf(id: String, ticket: Int): List<Possession>? {
        val all = mutableListOf<Possession>()
        var page = 1
        while (true) {
            val result = inventory.list(page, InventoryFilter(cardId = id))
            if (ticket != generation) return null
            when (result) {
                is InventoryResult.Success -> {
                    all += result.possessions.items
                    if (!result.possessions.hasMore) return all
                    page++
                }

                is InventoryResult.Failed -> {
                    fail(result.failure)
                    return null
                }
            }
        }
    }

    private suspend fun fetch(id: String, ticket: Int): CatalogCard? {
        val result = catalog.card(id)
        if (ticket != generation) return null
        return when (result) {
            is CardResult.Success -> result.card

            CardResult.NotFound -> {
                mutableState.update { it.copy(isLoading = false, notFound = true) }
                null
            }

            is CardResult.Failed -> {
                fail(result.failure)
                null
            }
        }
    }

    private fun fail(failure: RequestFailure) =
        mutableState.update { it.copy(isLoading = false, failure = failure) }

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
                generation++
                mutableState.update { it.copy(isChangingFinish = true, finishError = null) }
                viewModelScope.launch {
                    val result = inventory.update(editing.id, finish, quantity.value)
                    mutableState.update { it.withFinishResult(result, editing.id) }
                    if (result is ChangeFinishResult.Success ||
                        result is ChangeFinishResult.NotFound
                    ) {
                        reload(preserveOwned = true)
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
        generation++
        mutableState.update { it.copy(isRemoving = true, removeError = null) }
        viewModelScope.launch {
            val result = inventory.remove(removing.id)
            mutableState.update {
                when (result) {
                    RemoveResult.Success -> it.withoutPossession(removing.id)
                        .copy(isRemoving = false, removing = null)

                    RemoveResult.NotFound -> it.withoutPossession(removing.id)
                        .copy(isRemoving = false, removeError = FinishError.NotFound)

                    is RemoveResult.Failed ->
                        it.copy(
                            isRemoving = false,
                            removeError = FinishError.Request(result.failure)
                        )
                }
            }
            if (result !is RemoveResult.Failed) reload(preserveOwned = true)
        }
    }
}

private fun CardDetailUiState.withoutPossession(id: String): CardDetailUiState =
    copy(owned = owned?.copy(possessions = owned.possessions.filterNot { it.id == id }))

private fun CardDetailUiState.withFinishResult(result: ChangeFinishResult, sourceId: String) =
    when (result) {
        is ChangeFinishResult.Success -> copy(
            owned = OwnedCard(
                result.possession.card,
                (
                    owned?.possessions.orEmpty().filterNot {
                        it.id == sourceId || it.id == result.possession.id
                    } + result.possession
                    ).sortedBy { it.finish.ordinal }
            ),
            isChangingFinish = false,
            editing = null
        )

        ChangeFinishResult.NotFound -> withoutPossession(sourceId)
            .copy(isChangingFinish = false, finishError = FinishError.NotFound)

        ChangeFinishResult.FinishNotAvailable ->
            copy(isChangingFinish = false, finishError = FinishError.NotAvailable)

        ChangeFinishResult.QuantityOverflow ->
            copy(isChangingFinish = false, finishError = FinishError.Overflow)

        is ChangeFinishResult.InvalidQuantity ->
            copy(isChangingFinish = false, quantityError = result.error)

        is ChangeFinishResult.Failed ->
            copy(isChangingFinish = false, finishError = FinishError.Request(result.failure))
    }
