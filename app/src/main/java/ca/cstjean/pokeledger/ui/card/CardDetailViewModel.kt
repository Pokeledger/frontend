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
    val isChangingFinish: Boolean = false,
    val finishError: FinishError? = null
)

/**
 * « Fiche de la carte »: the card, and what the account owns of it, in every finish (read from the
 * server, never kept locally). The finish of each possession can be changed here (RM-INV-05).
 */
@HiltViewModel
class CardDetailViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val inventory: InventoryRepository
) : ViewModel() {

    private val mutableState = MutableStateFlow(CardDetailUiState())
    val state: StateFlow<CardDetailUiState> = mutableState.asStateFlow()

    private var cardId: String? = null
    private var loadJob: Job? = null

    /**
     * Shows [id]. [known] is the card when the caller has it (a personal card is not in the catalog);
     * otherwise it is read from the possessions, then from the catalog. Opening the same card again (back
     * from an addition) reads its possessions again.
     */
    fun open(id: String, known: CatalogCard?) {
        cardId = id
        mutableState.update { it.copy(card = known ?: it.card) }
        refresh()
    }

    /** Reads the possessions again (after an addition, for example). */
    fun refresh() {
        val id = cardId ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.update { it.copy(isLoading = it.owned == null, failure = null) }
            val possessions = possessionsOf(id)
            if (possessions == null) return@launch
            val card = possessions.firstOrNull()?.card ?: mutableState.value.card ?: fetch(id)
            if (card == null) return@launch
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
    private suspend fun possessionsOf(id: String): List<Possession>? {
        val all = mutableListOf<Possession>()
        var page = 1
        while (true) {
            when (val result = inventory.list(page, InventoryFilter(cardId = id))) {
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

    private suspend fun fetch(id: String): CatalogCard? = when (val result = catalog.card(id)) {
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

    private fun fail(failure: RequestFailure) =
        mutableState.update { it.copy(isLoading = false, failure = failure) }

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
            val result = inventory.changeFinish(editing.id, finish)
            mutableState.update { it.withFinishResult(result) }
            // The result can merge two possessions: they are read again, not patched.
            if (result is ChangeFinishResult.Success || result is ChangeFinishResult.NotFound) {
                refresh()
            }
        }
    }

    private fun CardDetailUiState.withFinishResult(result: ChangeFinishResult) = when (result) {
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
}
