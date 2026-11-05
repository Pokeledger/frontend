package ca.cstjean.pokeledger.data.goals.remote

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import kotlinx.serialization.Serializable

// JSON shapes of the goals contract (goals-contract.md).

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
    val isSecret: Boolean = false
)

@Serializable
data class GoalDto(
    val id: String,
    val name: String,
    val kind: String,
    val setId: String? = null,
    val setName: String? = null,
    val targets: List<GoalTargetDto> = emptyList()
)

@Serializable
data class GoalSummaryDto(
    val id: String,
    val name: String,
    val kind: String,
    val setId: String? = null,
    val setName: String? = null,
    val targetCount: Int = 0
)

@Serializable
data class GoalListDto(val items: List<GoalSummaryDto>)

@Serializable
data class SetOptionDto(val id: String, val name: String)

@Serializable
data class SetOptionListDto(val items: List<SetOptionDto>)

@Serializable
data class DeletedGoalDto(val id: String)
