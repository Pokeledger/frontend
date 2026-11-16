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
import kotlinx.coroutines.delay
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

    /** The binder changed meanwhile (another phone, O3): read again before placing. */
    data object Conflict : PlaceError

    data class Request(val failure: RequestFailure) : PlaceError
}

/**
 * The binders next to one card. [binders] are all of them and tell which possessions of the card each one
 * holds; [placedIn] is the name of the binder the last placement went into, shown once the server confirmed it.
 * While the user searches ([query] not blank), [results] are the binders whose name matches, read from the
 * server as the user types; otherwise the picker lists [binders].
 */
data class CardBindersUiState(
    val cardId: String? = null,
    val binders: List<BinderSummary> = emptyList(),
    val isLoading: Boolean = false,
    val failure: RequestFailure? = null,
    /** The binder a placement is in progress for. */
    val placingIn: String? = null,
    val placeError: PlaceError? = null,
    val placedIn: String? = null,
    val query: String = "",
    val results: List<BinderSummary>? = null,
    val isSearching: Boolean = false,
    val searchFailure: RequestFailure? = null,
    /** Set when a placement left nothing more to add: the picker closes, then calls `consumeClose`. */
    val closeRequested: Boolean = false
) {
    /** The binders that hold [possession] already. */
    fun holding(possession: Possession): List<BinderSummary> =
        binders.filter { possession.id in it.possessionIds }

    /** The binders holding at least one possession of the card, by name. */
    val holdingAny: List<BinderSummary> get() = binders.filter { it.possessionIds.isNotEmpty() }

    /** What the picker lists: the search results, or every binder. */
    val shown: List<BinderSummary> get() = results ?: binders
}

/**
 * « Ajouter à un classeur » of the card detail (RM-BND-03, RM-BND-04): places a possession of this card in
 * one binder at a time. Binders and what they hold are read from the server each time, never kept. With many
 * binders the user can search by name; the picker closes by itself once no other binder lacks the possession.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // Reading, searching and placing: one function per step.
class CardBindersViewModel @Inject constructor(private val repository: BinderRepository) :
    ViewModel() {

    private val mutableState = MutableStateFlow(CardBindersUiState())
    val state: StateFlow<CardBindersUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var searchTicket = 0

    /** Reads the binders for card [cardId]; called again whenever its possessions were read again. */
    fun load(cardId: String) {
        if (mutableState.value.cardId != cardId) {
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

    /** Searches the binders by name as the user types; a blank text lists every binder again. */
    fun search(text: String) {
        mutableState.update { it.copy(query = text, searchFailure = null) }
        searchJob?.cancel()
        val ticket = ++searchTicket
        val cardId = mutableState.value.cardId
        if (text.isBlank() || cardId == null) {
            mutableState.update { it.copy(results = null, isSearching = false) }
            return
        }
        mutableState.update { it.copy(isSearching = true) }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MILLIS)
            val result = repository.list(cardId, text)
            // An older answer never replaces a newer one.
            if (ticket != searchTicket) return@launch
            when (result) {
                is BindersResult.Success -> mutableState.update {
                    it.copy(results = result.binders, isSearching = false)
                }

                is BindersResult.Failed -> mutableState.update {
                    it.copy(isSearching = false, searchFailure = result.failure)
                }
            }
        }
    }

    /** The picker was closed by the user: its messages and its search go away. */
    fun clearMessages() {
        clearSearch()
        mutableState.update { it.copy(placeError = null, placedIn = null, closeRequested = false) }
    }

    /** The picker closed by itself: the confirmation stays, for the detail to show. */
    fun consumeClose() {
        clearSearch()
        mutableState.update { it.copy(closeRequested = false) }
    }

    private fun clearSearch() {
        searchJob?.cancel()
        searchTicket++
        mutableState.update {
            it.copy(query = "", results = null, isSearching = false, searchFailure = null)
        }
    }

    /** Places [possession] in [binder]; the binder is shown as holding it only once the server confirmed. */
    fun place(binder: BinderSummary, possession: Possession) {
        val current = mutableState.value
        val cardId = current.cardId ?: return
        // N1.3: one entry per card: a binder that holds this card in any finish is already done.
        if (current.placingIn != null || binder.possessionIds.isNotEmpty()) return
        mutableState.update { it.copy(placingIn = binder.id, placeError = null, placedIn = null) }
        viewModelScope.launch {
            val result = repository.add(binder.id, possession.id, binder.revision)
            val error = when (result) {
                AddToBinderResult.Added -> null
                AddToBinderResult.AlreadyIn -> PlaceError.AlreadyIn
                AddToBinderResult.PossessionNotFound -> PlaceError.PossessionGone
                AddToBinderResult.BinderNotFound -> PlaceError.BinderGone
                AddToBinderResult.Conflict -> PlaceError.Conflict
                is AddToBinderResult.Failed -> PlaceError.Request(result.failure)
            }
            // Nothing left to add: every other binder already holds this card (or there is a single binder).
            val nothingLeft = error == null && current.binders.none {
                it.id != binder.id && it.possessionIds.isEmpty()
            }
            mutableState.update {
                it.copy(
                    placingIn = null,
                    placeError = error,
                    placedIn = binder.name.takeIf { error == null },
                    closeRequested = nothingLeft
                )
            }
            // Whatever the answer, the server knows best which binders hold what.
            if (result !is AddToBinderResult.Failed) {
                load(cardId)
                mutableState.value.query.takeIf { it.isNotBlank() }?.let(::search)
            }
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MILLIS = 300L
    }
}
