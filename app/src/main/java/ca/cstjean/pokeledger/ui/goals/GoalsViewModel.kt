package ca.cstjean.pokeledger.ui.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.goals.DeleteGoalResult
import ca.cstjean.pokeledger.domain.goals.GoalRepository
import ca.cstjean.pokeledger.domain.goals.GoalResult
import ca.cstjean.pokeledger.domain.goals.GoalSummary
import ca.cstjean.pokeledger.domain.goals.GoalsResult
import ca.cstjean.pokeledger.domain.goals.OwnedPhotos
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
@Suppress("TooManyFunctions") // List actions and independent detail retries share the same state.
class GoalsViewModel @Inject constructor(
    private val repository: GoalRepository,
    private val ownedPhotos: OwnedPhotos
) : ViewModel() {

    private val mutableState = MutableStateFlow(GoalsUiState())
    val state: StateFlow<GoalsUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var generation = 0

    /**
     * Reads the list and the cards of each goal again, so the progress follows the cards added since. What is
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
        val ticket = ++generation
        loadJob = viewModelScope.launch {
            mutableState.update {
                it.copy(
                    isLoading = it.goals.isEmpty() && !pulled,
                    isRefreshing = pulled || it.goals.isNotEmpty(),
                    failure = null,
                    loadingDetails = emptySet()
                )
            }
            when (val result = repository.list()) {
                is GoalsResult.Success -> {
                    val ids = result.goals.map { it.id }.toSet()
                    mutableState.update {
                        it.copy(
                            goals = result.goals,
                            isLoading = false,
                            isRefreshing = true,
                            // A goal deleted elsewhere loses its strip.
                            details = it.details.filterKeys(ids::contains),
                            detailFailures = it.detailFailures.filterKeys(ids::contains)
                        )
                    }
                    loadDetails(result.goals, ticket)
                    loadPhotos(refresh = pulled, ticket = ticket)
                    mutableState.update { it.copy(isRefreshing = false) }
                }

                is GoalsResult.Failed -> mutableState.update {
                    it.copy(isLoading = false, isRefreshing = false, failure = result.failure)
                }
            }
        }
    }

    // The wanted cards of each goal, for its strip of missing and acquired cards: the list only
    // gives counts. A failed detail keeps its last strip with an explicit warning and its own retry.
    private suspend fun loadDetails(goals: List<GoalSummary>, ticket: Int) = coroutineScope {
        goals.map { goal ->
            async { readDetail(goal.id, ticket) }
        }.awaitAll()
    }

    fun retryDetail(id: String) {
        val current = mutableState.value
        if (current.isRefreshing || id in current.loadingDetails ||
            current.goals.none { it.id == id }
        ) {
            return
        }
        val ticket = generation
        mutableState.update { it.copy(loadingDetails = it.loadingDetails + id) }
        viewModelScope.launch {
            readDetail(id, ticket)
            if (ticket == generation) loadPhotos(refresh = false, ticket = ticket)
        }
    }

    private suspend fun readDetail(id: String, ticket: Int) {
        mutableState.update { it.copy(loadingDetails = it.loadingDetails + id) }
        val result = repository.getForList(id)
        if (ticket != generation) return
        mutableState.update { state ->
            val ready = state.copy(loadingDetails = state.loadingDetails - id)
            when (result) {
                is GoalResult.Success -> ready.copy(
                    details = state.details + (id to result.goal),
                    goals = state.goals.map { summary ->
                        if (summary.id ==
                            id
                        ) {
                            summary.copy(
                                progress = result.goal.serverProgress ?: summary.progress,
                                secretProgress = result.goal.secretProgress
                            )
                        } else {
                            summary
                        }
                    },
                    detailFailures = state.detailFailures - id
                )

                is GoalResult.Failed -> ready.copy(
                    detailFailures =
                        state.detailFailures + (id to result.failure)
                )

                // Deleted between the summary and detail reads: no obsolete strip remains.
                GoalResult.NotFound -> ready.copy(
                    goals = state.goals.filterNot { it.id == id },
                    details = state.details - id,
                    detailFailures = state.detailFailures - id
                )
            }
        }
    }

    // The acquired cards show the photo of the user's copy (from the inventory); the missing ones keep the
    // catalog picture. Without an acquired card, the inventory is not read; it is read once until it changes in
    // this app, or a pull ([refresh]) asks again. A failed page keeps the photos already shown.
    private suspend fun loadPhotos(refresh: Boolean, ticket: Int) {
        val acquired = mutableState.value.details.values
            .flatMap { goal -> goal.targets.filter { it.isComplete }.map { it.card.id } }
            .toSet()
        val result = ownedPhotos.of(acquired, refresh)
        if (ticket != generation) return
        mutableState.update {
            it.copy(photos = if (result.complete) result.photos else it.photos + result.photos)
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
