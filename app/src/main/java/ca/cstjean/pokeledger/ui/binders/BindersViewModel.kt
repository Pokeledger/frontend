package ca.cstjean.pokeledger.ui.binders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.binders.BinderNameError
import ca.cstjean.pokeledger.domain.binders.BinderRepository
import ca.cstjean.pokeledger.domain.binders.BinderRules
import ca.cstjean.pokeledger.domain.binders.BinderSummary
import ca.cstjean.pokeledger.domain.binders.BindersResult
import ca.cstjean.pokeledger.domain.binders.DeleteBinderResult
import ca.cstjean.pokeledger.domain.binders.SaveBinderResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the list confirms after the server answered: nothing is announced before that. */
enum class BindersNotice { CREATED, RENAMED, DELETED, CONFLICT }

/** The create / rename form. What the user typed survives every error. */
data class BinderForm(
    /** The binder being renamed; null when creating. */
    val binderId: String? = null,
    val name: String = "",
    /** The colour chosen (N1), one of BinderColors or null for the default. */
    val color: String? = null,
    /** The binder as read, whose revision is sent with the change; null when creating. */
    val source: BinderSummary? = null,
    val error: BinderNameError? = null,
    val isSaving: Boolean = false,
    val failure: RequestFailure? = null
) {
    val isRenaming: Boolean get() = binderId != null
}

/**
 * State of the binder list. Three distinct situations: loading ([isLoading]), error ([failure] with no
 * [binders]) and empty ([binders] empty with neither of the others).
 */
data class BindersUiState(
    val binders: List<BinderSummary> = emptyList(),
    val isLoading: Boolean = true,
    val failure: RequestFailure? = null,
    val notice: BindersNotice? = null,
    val form: BinderForm? = null,
    /** The binder the user is asked to confirm the deletion of. */
    val pendingDelete: BinderSummary? = null,
    val isDeleting: Boolean = false,
    val deleteFailure: RequestFailure? = null
)

/**
 * The binders of the account (RM-BND-01, RM-BND-02): list, create, rename, delete. The server owns the data:
 * every success is read again from it, and nothing is announced before it answered.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // List, form and deletion: one function per step.
class BindersViewModel @Inject constructor(private val repository: BinderRepository) :
    ViewModel() {

    private val mutableState = MutableStateFlow(BindersUiState())
    val state: StateFlow<BindersUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null

    /** Reads the list again; what is on screen stays until the new answer arrives. */
    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true, failure = null) }
            when (val result = repository.list()) {
                is BindersResult.Success -> mutableState.update {
                    it.copy(binders = result.binders, isLoading = false)
                }

                is BindersResult.Failed -> mutableState.update {
                    it.copy(isLoading = false, failure = result.failure)
                }
            }
        }
    }

    /** Called each time the tab is shown: an old notice is dropped, then the list is read again. */
    fun open() {
        mutableState.update { it.copy(notice = null) }
        refresh()
    }

    fun dismissNotice() = mutableState.update { it.copy(notice = null) }

    fun startCreate() = mutableState.update { it.copy(form = BinderForm(), notice = null) }

    fun startRename(binder: BinderSummary) = mutableState.update {
        it.copy(
            form = BinderForm(
                binderId = binder.id,
                name = binder.name,
                color = binder.color,
                source = binder
            ),
            notice = null
        )
    }

    fun onNameChange(value: String) = mutableState.update { state ->
        state.copy(
            form = state.form?.takeIf { !it.isSaving }
                ?.copy(name = value, error = null, failure = null) ?: state.form
        )
    }

    fun onColorChange(color: String?) = mutableState.update { state ->
        state.copy(form = state.form?.takeIf { !it.isSaving }?.copy(color = color) ?: state.form)
    }

    fun cancelForm() {
        if (mutableState.value.form?.isSaving == true) return
        mutableState.update { it.copy(form = null) }
    }

    /** Checks the name, then asks the server; the form closes only once the server confirmed. */
    @Suppress("ReturnCount") // Guard clauses.
    fun saveForm() {
        val form = mutableState.value.form ?: return
        if (form.isSaving) return
        val error = BinderRules.nameError(form.name)
        if (error != null) {
            mutableState.update { it.copy(form = form.copy(error = error)) }
            return
        }
        mutableState.update { it.copy(form = form.copy(isSaving = true, failure = null)) }
        viewModelScope.launch {
            val source = form.source
            val result = if (source == null) {
                repository.create(form.name, form.color)
            } else {
                repository.update(source, form.name, form.color)
            }
            when (result) {
                is SaveBinderResult.Saved -> {
                    val notice = if (form.isRenaming) {
                        BindersNotice.RENAMED
                    } else {
                        BindersNotice.CREATED
                    }
                    mutableState.update { it.copy(form = null, notice = notice) }
                    refresh()
                }

                is SaveBinderResult.Rejected -> mutableState.update {
                    it.copy(form = form.copy(isSaving = false, error = result.error))
                }

                // Changed from another phone: the list shows it as it is now, and says so.
                SaveBinderResult.Conflict -> {
                    mutableState.update { it.copy(form = null, notice = BindersNotice.CONFLICT) }
                    refresh()
                }

                // Renamed binder deleted elsewhere: nothing to rename, the list shows what is left.
                SaveBinderResult.NotFound -> {
                    mutableState.update { it.copy(form = null) }
                    refresh()
                }

                is SaveBinderResult.Failed -> mutableState.update {
                    it.copy(form = form.copy(isSaving = false, failure = result.failure))
                }
            }
        }
    }

    fun askDelete(binder: BinderSummary) {
        if (mutableState.value.isDeleting) return
        mutableState.update {
            it.copy(pendingDelete = binder, deleteFailure = null, notice = null)
        }
    }

    fun cancelDelete() {
        if (mutableState.value.isDeleting) return
        mutableState.update { it.copy(pendingDelete = null, deleteFailure = null) }
    }

    /** Deletes the binder once the user confirmed; the possessions it held stay in the inventory. */
    fun confirmDelete() {
        val current = mutableState.value
        val binder = current.pendingDelete ?: return
        if (current.isDeleting) return
        mutableState.update { it.copy(isDeleting = true, deleteFailure = null) }
        viewModelScope.launch {
            when (val result = repository.delete(binder.id)) {
                // Already gone counts as deleted: the list is read again either way.
                DeleteBinderResult.Deleted, DeleteBinderResult.NotFound -> {
                    mutableState.update {
                        it.copy(
                            isDeleting = false,
                            pendingDelete = null,
                            notice = BindersNotice.DELETED
                        )
                    }
                    refresh()
                }

                is DeleteBinderResult.Failed -> mutableState.update {
                    it.copy(isDeleting = false, deleteFailure = result.failure)
                }
            }
        }
    }
}
