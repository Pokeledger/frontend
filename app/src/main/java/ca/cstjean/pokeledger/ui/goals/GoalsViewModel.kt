package ca.cstjean.pokeledger.ui.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.goals.DeleteGoalResult
import ca.cstjean.pokeledger.domain.goals.GoalRepository
import ca.cstjean.pokeledger.domain.goals.GoalSummary
import ca.cstjean.pokeledger.domain.goals.GoalsResult
import ca.cstjean.pokeledger.domain.goals.MissingResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class GoalsViewModel @Inject constructor(private val repository: GoalRepository) : ViewModel() {

    private val mutableState = MutableStateFlow(GoalsUiState())
    val state: StateFlow<GoalsUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null

    /**
     * Reads the list and the missing cards again, so the progress follows the cards added since. What is
     * on screen stays until the new answers arrive.
     */
    fun refresh() = load(pulled = false)

    /** « Pull to refresh »: the same reading, the goals staying on screen; a pull while one runs is ignored. */
    fun pullToRefresh() {
        if (mutableState.value.isRefreshing) return
        load(pulled = true)
    }

    private fun load(pulled: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.update {
                it.copy(
                    isLoading = it.goals.isEmpty() && !pulled,
                    isRefreshing = pulled,
                    failure = null,
                    missingFailure = null
                )
            }
            val missing = async { repository.missing() }
            when (val result = repository.list()) {
                is GoalsResult.Success -> mutableState.update {
                    it.copy(goals = result.goals, isLoading = false, isRefreshing = false)
                }

                is GoalsResult.Failed -> mutableState.update {
                    it.copy(isLoading = false, isRefreshing = false, failure = result.failure)
                }
            }
            when (val result = missing.await()) {
                is MissingResult.Success -> mutableState.update { it.copy(missing = result.cards) }

                is MissingResult.Failed -> mutableState.update {
                    it.copy(missingFailure = result.failure)
                }
            }
        }
    }

    /**
     * Called each time the list is shown. [afterSave] is true when the editor just closed after a save the
     * server confirmed: that is announced. Otherwise an old notice is dropped, then the list is read again.
     */
    fun open(afterSave: Boolean) {
        mutableState.update {
            it.copy(
                notice = if (afterSave) GoalsNotice.SAVED else null,
                noticeCount = if (afterSave) it.noticeCount + 1 else it.noticeCount
            )
        }
        refresh()
    }

    fun dismissNotice() = mutableState.update { it.copy(notice = null) }

    fun askDelete(goal: GoalSummary) {
        if (mutableState.value.isDeleting) return
        mutableState.update { it.copy(pendingDelete = goal, deleteFailure = null, notice = null) }
    }

    fun cancelDelete() {
        if (mutableState.value.isDeleting) return
        mutableState.update { it.copy(pendingDelete = null, deleteFailure = null) }
    }

    /** Deletes the goal once the user confirmed. Nothing is announced before the server answered. */
    fun confirmDelete() {
        val current = mutableState.value
        val goal = current.pendingDelete ?: return
        if (current.isDeleting) return
        mutableState.update { it.copy(isDeleting = true, deleteFailure = null) }
        viewModelScope.launch {
            when (val result = repository.delete(goal.id)) {
                // Already gone counts as deleted: the list is read again either way.
                DeleteGoalResult.Deleted, DeleteGoalResult.NotFound -> {
                    mutableState.update {
                        it.copy(
                            isDeleting = false,
                            pendingDelete = null,
                            notice = GoalsNotice.DELETED,
                            noticeCount = it.noticeCount + 1
                        )
                    }
                    refresh()
                }

                is DeleteGoalResult.Failed -> mutableState.update {
                    it.copy(isDeleting = false, deleteFailure = result.failure)
                }
            }
        }
    }
}
