package ca.cstjean.pokeledger.ui.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.Goal
import ca.cstjean.pokeledger.domain.goals.GoalRepository
import ca.cstjean.pokeledger.domain.goals.GoalResult
import ca.cstjean.pokeledger.domain.goals.GoalTarget
import ca.cstjean.pokeledger.domain.goals.OwnedPhotos
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which cards of a goal its page shows. */
enum class GoalCardFilter { ALL, OWNED, MISSING, SECRET }

/**
 * State of the page of a goal. [goal] stays on screen while it is read again; [notFound] says it no longer
 * exists for this account. Owned means a card reached its target (RM-GOL-06); missing, that it did not.
 */
data class GoalDetailUiState(
    /** The goal this state is about: a page opened on another goal waits for its own. */
    val goalId: String? = null,
    val goal: Goal? = null,
    val isLoading: Boolean = true,
    val failure: RequestFailure? = null,
    val notFound: Boolean = false,
    val filter: GoalCardFilter = GoalCardFilter.ALL,
    /** The photo of the user's copy of each acquired card, by card id (from the inventory). */
    val photos: Map<String, String> = emptyMap()
) {
    val owned: List<GoalTarget> get() = goal?.targets.orEmpty().filter { it.isComplete }

    val missing: List<GoalTarget> get() = goal?.targets.orEmpty().filterNot { it.isComplete }

    val secret: List<GoalTarget> get() = goal?.secretTargets.orEmpty()

    /** Whether the card [cardId] of this goal is still missing: its detail then offers to add it. */
    fun isMissing(cardId: String): Boolean = missing.any { it.card.id == cardId }

    /** The cards of the filter: the missing ones first, the highest priority first. */
    val shown: List<GoalTarget>
        get() = when (filter) {
            GoalCardFilter.ALL -> goal?.targets.orEmpty()
            GoalCardFilter.OWNED -> owned
            GoalCardFilter.MISSING -> missing
            GoalCardFilter.SECRET -> secret
        }.sortedWith(compareBy({ it.isComplete }, { it.priority.ordinal }))
}

@HiltViewModel
class GoalDetailViewModel @Inject constructor(
    private val repository: GoalRepository,
    private val ownedPhotos: OwnedPhotos
) : ViewModel() {

    private val mutableState = MutableStateFlow(GoalDetailUiState())
    val state: StateFlow<GoalDetailUiState> = mutableState.asStateFlow()

    private var goalId: String? = null
    private var loadJob: Job? = null

    /** Reads goal [id], each time the page is shown: a card added or a change shows up. */
    fun open(id: String) {
        if (id != goalId) mutableState.value = GoalDetailUiState(goalId = id)
        goalId = id
        load()
    }

    fun retry() = load()

    fun selectFilter(filter: GoalCardFilter) = mutableState.update { it.copy(filter = filter) }

    private fun load() {
        val id = goalId ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.update {
                it.copy(isLoading = true, failure = null, notFound = false)
            }
            when (val result = repository.get(id)) {
                is GoalResult.Success -> {
                    mutableState.update { it.copy(goal = result.goal, isLoading = false) }
                    val acquired = result.goal.targets.filter { it.isComplete }.map { it.card.id }
                    // Read once until the inventory changes; a failed page keeps the photos shown.
                    val photos = ownedPhotos.of(acquired.toSet())
                    mutableState.update {
                        it.copy(
                            photos = if (photos.complete) {
                                photos.photos
                            } else {
                                it.photos +
                                    photos.photos
                            }
                        )
                    }
                }

                GoalResult.NotFound -> mutableState.update {
                    it.copy(goal = null, isLoading = false, notFound = true)
                }

                is GoalResult.Failed -> mutableState.update {
                    it.copy(isLoading = false, failure = result.failure)
                }
            }
        }
    }
}
