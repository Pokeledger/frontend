package ca.cstjean.pokeledger.ui.binders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.binders.Binder
import ca.cstjean.pokeledger.domain.binders.BinderEntry
import ca.cstjean.pokeledger.domain.binders.BinderRepository
import ca.cstjean.pokeledger.domain.binders.BinderResult
import ca.cstjean.pokeledger.domain.binders.BinderRules
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.binders.LineageCoverage
import ca.cstjean.pokeledger.domain.binders.RemoveFromBinderResult
import ca.cstjean.pokeledger.domain.binders.ReorderResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the detail confirms after the server answered. */
enum class BinderNotice { ORDER_SAVED, REMOVED, CONFLICT }

/** Why the new order was not saved; the order the user made is kept either way. */
sealed interface OrderError {
    /** The binder changed elsewhere since it was read: it has to be read again. */
    data object OutOfDate : OrderError

    data object PartiallySaved : OrderError

    data class Request(val failure: RequestFailure) : OrderError
}

/**
 * State of one binder. [entries] are the cards as the server listed them for [sort]; while the placement is
 * being edited ([isEditing]), the user moves the cards of [draft], and nothing is saved before « Enregistrer ».
 */
data class BinderDetailUiState(
    val binderId: String? = null,
    val name: String = "",
    /** Colour of the binder, null for the default. */
    val color: String? = null,
    /** Revision read, sent back with every change. */
    val revision: Int = 0,
    val sort: BinderSort = BinderSort.CUSTOM,
    /** The sort asked and not yet answered by the server: shown as chosen, with the cards of [sort]. */
    val pendingSort: BinderSort? = null,
    val entries: List<BinderEntry> = emptyList(),
    val coverage: LineageCoverage? = null,
    val isLoading: Boolean = true,
    val failure: RequestFailure? = null,
    /** The binder no longer exists for this account. */
    val notFound: Boolean = false,
    val isEditing: Boolean = false,
    val draft: List<BinderEntry> = emptyList(),
    val isSaving: Boolean = false,
    val orderError: OrderError? = null,
    /** The user left the placement with changes not saved: asked to confirm. */
    val askDiscard: Boolean = false,
    val pendingRemove: BinderEntry? = null,
    val isRemoving: Boolean = false,
    val removeFailure: RequestFailure? = null,
    val notice: BinderNotice? = null
) {
    /** The cards on screen: the draft while editing. */
    val shown: List<BinderEntry> get() = if (isEditing) draft else entries

    /** The sort the user last chose. */
    val shownSort: BinderSort get() = pendingSort ?: sort

    val hasChanges: Boolean get() = isEditing && draft.map { it.id } != entries.map { it.id }
}

/**
 * The content of one binder (RM-BND-03 to 06). The personal order is only changed by [saveOrder]; the sorts by
 * number and by lineage are views read from the server, so going back to « Mon ordre » gives the saved order
 * again, after a reload too. Removing a card from the binder asks first and never touches the inventory.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // Sorts, placement and removal: one function per step.
class BinderDetailViewModel @Inject constructor(private val repository: BinderRepository) :
    ViewModel() {

    private val mutableState = MutableStateFlow(BinderDetailUiState())
    val state: StateFlow<BinderDetailUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var visit = 0

    /** Shows binder [id]; called each time the screen is shown, so a return from a card reads it again. */
    fun open(id: String) {
        if (mutableState.value.binderId !=
            id
        ) {
            visit++
            mutableState.value = BinderDetailUiState(binderId = id)
        }
        if (!mutableState.value.isEditing) load()
    }

    fun retry() = load()

    private fun load(sort: BinderSort = mutableState.value.sort) {
        val id = mutableState.value.binderId ?: return
        loadJob?.cancel()
        mutableState.update {
            it.copy(
                isLoading = true,
                failure = null,
                pendingSort = sort.takeIf { asked -> asked != it.sort }
            )
        }
        loadJob = viewModelScope.launch {
            when (val result = repository.get(id, sort)) {
                is BinderResult.Success -> mutableState.update {
                    // A read that ends while the placement is open must not change what is being moved.
                    if (it.isEditing) {
                        it.copy(pendingSort = null, isLoading = false)
                    } else {
                        it.withBinder(result.binder).copy(sort = sort, pendingSort = null)
                    }
                }

                BinderResult.NotFound -> mutableState.update {
                    it.copy(isLoading = false, notFound = true, pendingSort = null)
                }

                is BinderResult.Failed -> mutableState.update {
                    it.copy(isLoading = false, failure = result.failure, pendingSort = null)
                }
            }
        }
    }

    private fun BinderDetailUiState.withBinder(binder: Binder) = copy(
        name = binder.name,
        color = binder.color,
        revision = binder.revision,
        entries = binder.entries,
        coverage = binder.coverage,
        isLoading = false,
        failure = null,
        notFound = false
    )

    /** Lists the cards in another order; « Mon ordre » gives the saved order back. */
    fun selectSort(sort: BinderSort) {
        val current = mutableState.value
        if (current.isEditing || current.isSaving || sort == current.shownSort) return
        // The sort is only confirmed once the server answered: a failed read keeps the sort shown.
        mutableState.update { it.copy(notice = null) }
        load(sort)
    }

    /** Opens the placement: only in the personal order, where the cards can be moved. */
    fun startEditing() {
        val current = mutableState.value
        if (current.shownSort != BinderSort.CUSTOM || current.isLoading ||
            current.entries.size < 2
        ) {
            return
        }
        mutableState.update {
            it.copy(isEditing = true, draft = it.entries, orderError = null, notice = null)
        }
    }

    fun move(from: Int, to: Int) {
        if (mutableState.value.isSaving) return
        mutableState.update {
            it.copy(draft = BinderRules.move(it.draft, from, to), orderError = null)
        }
    }

    /** Leaves the placement; with moves not saved, the user is asked first. */
    fun cancelEditing() {
        val current = mutableState.value
        if (current.isSaving) return
        if (current.hasChanges) {
            mutableState.update { it.copy(askDiscard = true) }
        } else {
            stopEditing()
        }
    }

    fun keepEditing() = mutableState.update { it.copy(askDiscard = false) }

    fun discardChanges() = stopEditing()

    private fun stopEditing() = mutableState.update {
        it.copy(isEditing = false, draft = emptyList(), askDiscard = false, orderError = null)
    }

    /** Saves the order; the placement stays open, with the moves, if the server did not confirm. */
    @Suppress("ReturnCount", "LongMethod") // Guard clauses, then one branch per answer.
    fun saveOrder() {
        val current = mutableState.value
        val id = current.binderId ?: return
        if (!current.isEditing || current.isSaving) return
        if (!current.hasChanges) {
            stopEditing()
            return
        }
        mutableState.update { it.copy(isSaving = true, orderError = null) }
        val ticket = visit
        viewModelScope.launch {
            val result = repository.reorder(
                id,
                current.draft.map {
                    it.id
                },
                current.revision
            )
            if (ticket != visit) return@launch
            when (result) {
                is ReorderResult.Saved -> mutableState.update {
                    it.withBinder(result.binder).copy(
                        isEditing = false,
                        draft = emptyList(),
                        isSaving = false,
                        notice = BinderNotice.ORDER_SAVED
                    )
                }

                // The binder changed elsewhere: what was moved no longer fits, so it is read again.
                ReorderResult.OutOfDate -> {
                    mutableState.update {
                        it.copy(
                            isEditing = false,
                            draft = emptyList(),
                            isSaving = false,
                            orderError = OrderError.OutOfDate
                        )
                    }
                    load()
                }

                ReorderResult.PartiallySaved -> {
                    mutableState.update {
                        it.copy(
                            isEditing = false,
                            draft = emptyList(),
                            isSaving = false,
                            orderError = OrderError.PartiallySaved
                        )
                    }
                    load()
                }

                ReorderResult.NotFound -> mutableState.update {
                    it.copy(
                        isSaving = false,
                        isEditing = false,
                        draft = emptyList(),
                        notFound = true
                    )
                }

                is ReorderResult.Failed -> mutableState.update {
                    it.copy(isSaving = false, orderError = OrderError.Request(result.failure))
                }
            }
        }
    }

    fun dismissNotice() = mutableState.update { it.copy(notice = null) }

    fun askRemove(entry: BinderEntry) {
        if (mutableState.value.isRemoving || mutableState.value.isEditing) return
        mutableState.update { it.copy(pendingRemove = entry, removeFailure = null, notice = null) }
    }

    fun cancelRemove() {
        if (mutableState.value.isRemoving) return
        mutableState.update { it.copy(pendingRemove = null, removeFailure = null) }
    }

    /** Takes the card out of the binder once the user confirmed; the possession stays in the inventory. */
    @Suppress("ReturnCount", "LongMethod") // Guard clauses, then one branch per answer.
    fun confirmRemove() {
        val current = mutableState.value
        val id = current.binderId ?: return
        val entry = current.pendingRemove ?: return
        if (current.isRemoving) return
        mutableState.update { it.copy(isRemoving = true, removeFailure = null) }
        val ticket = visit
        viewModelScope.launch {
            val result = repository.remove(id, entry.possession.id, current.revision)
            if (ticket != visit) return@launch
            when (result) {
                // Already out counts as removed. A conflict removed nothing: the binder changed
                // meanwhile, and its current version is read and shown. Either way it is read again.
                RemoveFromBinderResult.Removed,
                RemoveFromBinderResult.NotFound,
                RemoveFromBinderResult.Conflict -> {
                    val notice = if (result == RemoveFromBinderResult.Conflict) {
                        BinderNotice.CONFLICT
                    } else {
                        BinderNotice.REMOVED
                    }
                    mutableState.update {
                        it.copy(isRemoving = false, pendingRemove = null, notice = notice)
                    }
                    load()
                }

                is RemoveFromBinderResult.Failed -> mutableState.update {
                    it.copy(isRemoving = false, removeFailure = result.failure)
                }
            }
        }
    }
}
