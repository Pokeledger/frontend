package ca.cstjean.pokeledger.ui.binders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.binders.AddToBinderResult
import ca.cstjean.pokeledger.domain.binders.BinderRepository
import ca.cstjean.pokeledger.domain.binders.BinderSummary
import ca.cstjean.pokeledger.domain.binders.BindersResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.Possession
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why a possession was not placed in a binder. Nothing changed; the user can try again or pick another. */
sealed interface PlaceError {
    data object AlreadyIn : PlaceError

    data object PossessionGone : PlaceError

    data object BinderGone : PlaceError

    data class Request(val failure: RequestFailure) : PlaceError
}

/**
 * The binders next to one card. [binders] tell which possessions of the card each one holds; [placedIn] is the
 * name of the binder the last placement went into, shown once the server confirmed it.
 */
data class CardBindersUiState(
    val cardId: String? = null,
    val binders: List<BinderSummary> = emptyList(),
    val isLoading: Boolean = false,
    val failure: RequestFailure? = null,
    /** The binder a placement is in progress for. */
    val placingIn: String? = null,
    val placeError: PlaceError? = null,
    val placedIn: String? = null
) {
    /** The binders that hold [possession] already. */
    fun holding(possession: Possession): List<BinderSummary> =
        binders.filter { possession.id in it.possessionIds }

    /** The binders holding at least one possession of the card, by name. */
    val holdingAny: List<BinderSummary> get() = binders.filter { it.possessionIds.isNotEmpty() }
}

/**
 * « Ajouter à un classeur » of the card detail (RM-BND-03, RM-BND-04): places a possession of this card in
 * one binder at a time. Binders and what they hold are read from the server each time, never kept.
 */
@HiltViewModel
class CardBindersViewModel @Inject constructor(private val repository: BinderRepository) :
    ViewModel() {

    private val mutableState = MutableStateFlow(CardBindersUiState())
    val state: StateFlow<CardBindersUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null

    /** Reads the binders for card [cardId]; called again whenever its possessions were read again. */
    fun load(cardId: String) {
        if (mutableState.value.cardId !=
            cardId
        ) {
            mutableState.value = CardBindersUiState(cardId = cardId)
        }
        loadJob?.cancel()
        mutableState.update { it.copy(isLoading = true, failure = null) }
        loadJob = viewModelScope.launch {
            when (val result = repository.list(cardId)) {
                is BindersResult.Success -> mutableState.update {
                    it.copy(binders = result.binders, isLoading = false)
                }

                is BindersResult.Failed -> mutableState.update {
                    it.copy(isLoading = false, failure = result.failure)
                }
            }
        }
    }

    fun retry() = mutableState.value.cardId?.let(::load) ?: Unit

    fun clearMessages() = mutableState.update { it.copy(placeError = null, placedIn = null) }

    /** Places [possession] in [binder]; the binder is shown as holding it only once the server confirmed. */
    fun place(binder: BinderSummary, possession: Possession) {
        val current = mutableState.value
        val cardId = current.cardId ?: return
        if (current.placingIn != null || possession.id in binder.possessionIds) return
        mutableState.update { it.copy(placingIn = binder.id, placeError = null, placedIn = null) }
        viewModelScope.launch {
            val result = repository.add(binder.id, possession.id)
            val error = when (result) {
                AddToBinderResult.Added -> null
                AddToBinderResult.AlreadyIn -> PlaceError.AlreadyIn
                AddToBinderResult.PossessionNotFound -> PlaceError.PossessionGone
                AddToBinderResult.BinderNotFound -> PlaceError.BinderGone
                is AddToBinderResult.Failed -> PlaceError.Request(result.failure)
            }
            mutableState.update {
                it.copy(
                    placingIn = null,
                    placeError = error,
                    placedIn = binder.name.takeIf { error == null }
                )
            }
            // Whatever the answer, the server knows best which binders hold what.
            if (result !is AddToBinderResult.Failed) load(cardId)
        }
    }
}
