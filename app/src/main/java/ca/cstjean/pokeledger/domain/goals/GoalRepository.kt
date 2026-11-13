package ca.cstjean.pokeledger.domain.goals

import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.QuantityError

/** A wanted card as the user entered it. [quantity] is already a valid whole number of at least 1. */
data class TargetInput(val cardId: String, val quantity: Int, val priority: Priority)

/**
 * What the user wants to save. For a [GoalKind.SET] goal, the server adds the base cards of [setId] at
 * [defaultPriority]; [targets] then holds only the explicit ones (for example secret cards).
 */
data class GoalDraft(
    val name: String,
    val kind: GoalKind,
    val setId: String?,
    val defaultPriority: Priority,
    val targets: List<TargetInput>
)

enum class SetError { REQUIRED, NOT_FOUND }

/** Why one wanted card was refused. Keyed by card id in [GoalRejection.targets]. */
sealed interface TargetError {
    data class Quantity(val error: QuantityError) : TargetError

    data object InvalidPriority : TargetError

    data object Duplicate : TargetError

    data object CardNotFound : TargetError
}

/** The refusals of a 400 answer, by field. Never empty. */
data class GoalRejection(
    val name: NameError? = null,
    val set: SetError? = null,
    val targets: Map<String, TargetError> = emptyMap()
)

sealed interface GoalsResult {
    data class Success(val goals: List<GoalSummary>) : GoalsResult

    data class Failed(val failure: RequestFailure) : GoalsResult
}

sealed interface GoalResult {
    data class Success(val goal: Goal) : GoalResult

    data object NotFound : GoalResult

    data class Failed(val failure: RequestFailure) : GoalResult
}

sealed interface SetOptionsResult {
    data class Success(val options: List<SetOption>) : SetOptionsResult

    data class Failed(val failure: RequestFailure) : SetOptionsResult
}

sealed interface SaveGoalResult {
    data class Saved(val goal: Goal) : SaveGoalResult

    data class Rejected(val rejection: GoalRejection) : SaveGoalResult

    /** The goal to update does not exist (any more) for this account. */
    data object NotFound : SaveGoalResult

    data class Failed(val failure: RequestFailure) : SaveGoalResult
}

sealed interface DeleteGoalResult {
    data object Deleted : DeleteGoalResult

    /** Already gone: the screen reads the list again. */
    data object NotFound : DeleteGoalResult

    data class Failed(val failure: RequestFailure) : DeleteGoalResult
}

sealed interface MissingResult {
    data class Success(val cards: List<MissingCard>) : MissingResult

    data class Failed(val failure: RequestFailure) : MissingResult
}

interface GoalRepository {
    suspend fun list(): GoalsResult

    /** The cards still missing across every goal of the account. */
    suspend fun missing(): MissingResult

    suspend fun get(id: String): GoalResult

    /** Card strips following a list read can share its completed inventory projection. */
    suspend fun getForList(id: String): GoalResult = get(id)

    suspend fun setOptions(): SetOptionsResult

    suspend fun create(draft: GoalDraft): SaveGoalResult

    /** Replaces the name and the wanted cards of goal [id]; its kind and extension never change. */
    suspend fun update(id: String, name: String, targets: List<TargetInput>): SaveGoalResult

    suspend fun delete(id: String): DeleteGoalResult
}
