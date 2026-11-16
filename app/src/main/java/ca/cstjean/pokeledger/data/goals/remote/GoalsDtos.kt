package ca.cstjean.pokeledger.data.goals.remote

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import kotlinx.serialization.Serializable

// JSON shapes of the goals contract (docs/api/goals-contract.md).

@Serializable
data class TargetRequestDto(val cardId: String, val targetQuantity: Int, val priority: String)

@Serializable
data class GoalCreateRequestDto(
    val name: String,
    val kind: String,
    val setId: String? = null,
    val defaultPriority: String,
    val targets: List<TargetRequestDto>
)

@Serializable
data class GoalUpdateRequestDto(val name: String, val targets: List<TargetRequestDto>)

@Serializable
data class GoalTargetDto(
    val card: CatalogCardDto,
    val targetQuantity: Int,
    val priority: String,
    val owned: Int = 0,
    /** C1: null when the server cannot tell (never counted as secret). */
    val isSecret: Boolean? = null
)

/**
 * Cards that reached their target, out of the cards counted (secret cards of a set goal are not), and the
 * copies: [acquired] (at most the target of each card), [target] and [missing] (RM-GOL-06).
 */
@Serializable
data class GoalProgressDto(
    val completed: Int,
    val total: Int,
    val acquired: Int = 0,
    val target: Int = 0,
    val missing: Int? = null
)

@Serializable
data class GoalDto(
    val id: String,
    val name: String,
    val kind: String,
    val setId: String? = null,
    val setName: String? = null,
    val targets: List<GoalTargetDto> = emptyList(),
    val progress: GoalProgressDto? = null,
    // Sent with the detail too (contract), but the app recomputes it from [targets], like the progress rule.
    val secretProgress: GoalProgressDto? = null
)

@Serializable
data class GoalSummaryDto(
    val id: String,
    val name: String,
    val kind: String,
    val setId: String? = null,
    val setName: String? = null,
    val targetCount: Int = 0,
    val progress: GoalProgressDto? = null,
    val secretProgress: GoalProgressDto? = null
)

@Serializable
data class GoalListDto(val items: List<GoalSummaryDto>)

/** A card still missing from at least one goal: the largest shortfall and the highest priority. */
@Serializable
data class MissingCardDto(
    val card: CatalogCardDto,
    val missing: Int,
    val priority: String,
    val goalCount: Int = 1
)

@Serializable
data class MissingCardListDto(val items: List<MissingCardDto>)

@Serializable
data class DeletedGoalDto(val id: String)
