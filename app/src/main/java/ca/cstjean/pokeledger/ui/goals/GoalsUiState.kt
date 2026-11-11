package ca.cstjean.pokeledger.ui.goals

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalSummary
import ca.cstjean.pokeledger.domain.goals.MissingCard
import ca.cstjean.pokeledger.domain.goals.NameError
import ca.cstjean.pokeledger.domain.goals.Priority
import ca.cstjean.pokeledger.domain.goals.SetError
import ca.cstjean.pokeledger.domain.goals.SetOption
import ca.cstjean.pokeledger.domain.goals.TargetError

/** What the list confirms after the server answered: nothing is announced before that. */
enum class GoalsNotice { SAVED, DELETED }

/**
 * State of the goals list. Three distinct situations: loading ([isLoading]), error ([failure] with no
 * [goals]) and empty ([goals] empty with neither of the others).
 */
data class GoalsUiState(
    val goals: List<GoalSummary> = emptyList(),
    val isLoading: Boolean = true,
    /** The list is read again by a pull, the goals staying on screen. */
    val isRefreshing: Boolean = false,
    val failure: RequestFailure? = null,
    val notice: GoalsNotice? = null,
    /** Counts the notices announced: two in a row of the same kind each get their own 2 seconds. */
    val noticeCount: Int = 0,
    /** The goal the user is asked to confirm the deletion of. */
    val pendingDelete: GoalSummary? = null,
    val isDeleting: Boolean = false,
    val deleteFailure: RequestFailure? = null,
    /** The cards still missing across every goal; null until the server answered. */
    val missing: List<MissingCard>? = null,
    val missingFailure: RequestFailure? = null
)

/**
 * A wanted card in the editor. [owned] is null until the server has read it: a card just picked has no
 * possession status yet, and the screen does not pretend it is "not owned".
 */
data class EditorTarget(
    val card: CatalogCard,
    val quantityText: String = DEFAULT_QUANTITY,
    val priority: Priority = Priority.MEDIUM,
    val owned: Int? = null,
    val isSecret: Boolean = false,
    val error: TargetError? = null
) {
    companion object {
        const val DEFAULT_QUANTITY = "1"
    }
}

/** State of the create/edit form. Every field the user typed survives an error. */
data class GoalEditorUiState(
    val goalId: String? = null,
    val isLoading: Boolean = false,
    val loadFailure: RequestFailure? = null,
    /** The goal being edited no longer exists for this account. */
    val notFound: Boolean = false,
    val name: String = "",
    val nameError: NameError? = null,
    val kind: GoalKind = GoalKind.WISHLIST,
    val setId: String? = null,
    val setName: String? = null,
    val setError: SetError? = null,
    val sets: List<SetOption> = emptyList(),
    val isLoadingSets: Boolean = false,
    val setsFailure: RequestFailure? = null,
    val defaultPriority: Priority = Priority.MEDIUM,
    val targets: List<EditorTarget> = emptyList(),
    val query: String = "",
    val results: List<CatalogCard> = emptyList(),
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val searched: Boolean = false,
    val searchFailure: RequestFailure? = null,
    val page: Int = 0,
    val hasMore: Boolean = false,
    /** The card the user tried to add twice (RM-GOL-08): it is refused and named. */
    val duplicate: CatalogCard? = null,
    val isSaving: Boolean = false,
    val saveFailure: RequestFailure? = null,
    /** Set once the server confirmed the save: the screen then hands over to the list. */
    val saved: Boolean = false,
    /** Counts the saves refused by the local checks: the screen then goes to the first field to fix. */
    val refusedSaves: Int = 0
) {
    val isEditing: Boolean get() = goalId != null

    val baseTargets: List<EditorTarget> get() = targets.filterNot { it.isSecret }

    val secretTargets: List<EditorTarget> get() = targets.filter { it.isSecret }
}
