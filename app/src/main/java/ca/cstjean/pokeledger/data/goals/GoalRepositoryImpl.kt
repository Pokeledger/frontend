package ca.cstjean.pokeledger.data.goals

import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.data.goals.remote.GoalCreateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalDto
import ca.cstjean.pokeledger.data.goals.remote.GoalProgressDto
import ca.cstjean.pokeledger.data.goals.remote.GoalSummaryDto
import ca.cstjean.pokeledger.data.goals.remote.GoalTargetDto
import ca.cstjean.pokeledger.data.goals.remote.GoalUpdateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalsApi
import ca.cstjean.pokeledger.data.goals.remote.PreparedGoalReads
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.DeleteGoalResult
import ca.cstjean.pokeledger.domain.goals.Goal
import ca.cstjean.pokeledger.domain.goals.GoalDraft
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import ca.cstjean.pokeledger.domain.goals.GoalRejection
import ca.cstjean.pokeledger.domain.goals.GoalRepository
import ca.cstjean.pokeledger.domain.goals.GoalResult
import ca.cstjean.pokeledger.domain.goals.GoalSummary
import ca.cstjean.pokeledger.domain.goals.GoalTarget
import ca.cstjean.pokeledger.domain.goals.GoalsResult
import ca.cstjean.pokeledger.domain.goals.MissingCard
import ca.cstjean.pokeledger.domain.goals.MissingResult
import ca.cstjean.pokeledger.domain.goals.NameError
import ca.cstjean.pokeledger.domain.goals.Priority
import ca.cstjean.pokeledger.domain.goals.SaveGoalResult
import ca.cstjean.pokeledger.domain.goals.SetError
import ca.cstjean.pokeledger.domain.goals.SetGoalSecrets
import ca.cstjean.pokeledger.domain.goals.SetOption
import ca.cstjean.pokeledger.domain.goals.SetOptionsResult
import ca.cstjean.pokeledger.domain.goals.TargetError
import ca.cstjean.pokeledger.domain.goals.TargetInput
import ca.cstjean.pokeledger.domain.inventory.QuantityError
import javax.inject.Inject
import retrofit2.Response

/** Maps the goals contract to domain results. */
@Suppress("TooManyFunctions") // One function per route of the contract, plus their mappings.
class GoalRepositoryImpl @Inject constructor(
    private val api: GoalsApi,
    private val catalog: CatalogApi,
    private val caller: ApiCaller,
    private val secrets: SetGoalSecrets? = null
) : GoalRepository {

    override suspend fun missing(): MissingResult =
        when (val outcome = caller.execute { api.missingCards() }) {
            is ApiOutcome.Success -> MissingResult.Success(
                outcome.body.items.mapNotNull { item ->
                    Priority.fromApi(item.priority)?.let {
                        MissingCard(item.card.toDomain(), item.missing, it, item.goalCount)
                    }
                }
            )

            is ApiOutcome.Rejected -> MissingResult.Failed(RequestFailure.SERVER)

            is ApiOutcome.Failed -> MissingResult.Failed(outcome.failure)
        }

    override suspend fun list(): GoalsResult = when (
        val outcome = caller.execute {
            api.listGoals()
        }
    ) {
        is ApiOutcome.Success ->
            GoalsResult.Success(outcome.body.items.mapNotNull { it.toDomain() })

        is ApiOutcome.Rejected -> GoalsResult.Failed(RequestFailure.SERVER)

        is ApiOutcome.Failed -> GoalsResult.Failed(outcome.failure)
    }

    override suspend fun get(id: String): GoalResult = readGoal { api.getGoal(id) }

    override suspend fun getForList(id: String): GoalResult = readGoal {
        (api as? PreparedGoalReads)?.getPreparedGoal(id) ?: api.getGoal(id)
    }

    private suspend fun readGoal(call: suspend () -> Response<GoalDto>): GoalResult =
        when (val outcome = caller.execute(call)) {
            is ApiOutcome.Success -> outcome.body.toDomain()?.let {
                secrets?.expand(it)
                    ?: GoalResult.Success(it)
            }
                ?: GoalResult.Failed(RequestFailure.SERVER)

            is ApiOutcome.Rejected ->
                if (outcome.error.code == CODE_GOAL_NOT_FOUND) {
                    GoalResult.NotFound
                } else {
                    GoalResult.Failed(RequestFailure.SERVER)
                }

            is ApiOutcome.Failed -> GoalResult.Failed(outcome.failure)
        }

    // The extensions a set goal can follow: the supported ones of the catalog (RM-CAT-09).
    override suspend fun setOptions(): SetOptionsResult =
        when (val outcome = caller.execute { catalog.sets() }) {
            is ApiOutcome.Success -> SetOptionsResult.Success(
                outcome.body.items.filter { it.supported }.map { SetOption(it.id, it.name) }
            )

            is ApiOutcome.Rejected -> SetOptionsResult.Failed(RequestFailure.SERVER)

            is ApiOutcome.Failed -> SetOptionsResult.Failed(outcome.failure)
        }

    override suspend fun create(draft: GoalDraft): SaveGoalResult {
        val extra = if (draft.kind == GoalKind.SET && draft.setId != null && secrets != null) {
            when (val result = secrets.cards(draft.setId)) {
                is SearchResult.Failed -> return SaveGoalResult.Failed(result.failure)

                is SearchResult.Success -> result.cards.items.filterNot { card ->
                    draft.targets.any {
                        it.cardId ==
                            card.id
                    }
                }
                    .map { TargetInput(it.id, 1, draft.defaultPriority) }
            }
        } else {
            emptyList()
        }
        val targets = draft.targets + extra
        val request = GoalCreateRequestDto(
            name = draft.name.trim(),
            kind = draft.kind.apiValue,
            setId = draft.setId.takeIf { draft.kind == GoalKind.SET },
            defaultPriority = draft.defaultPriority.apiValue,
            targets = targets.map { it.toDto() }
        )
        return save(targets) { api.createGoal(request) }
    }

    override suspend fun update(
        id: String,
        name: String,
        targets: List<TargetInput>
    ): SaveGoalResult {
        val request = GoalUpdateRequestDto(name.trim(), targets.map { it.toDto() })
        return save(targets) { api.updateGoal(id, request) }
    }

    override suspend fun delete(id: String): DeleteGoalResult =
        when (val outcome = caller.execute { api.deleteGoal(id) }) {
            is ApiOutcome.Success -> DeleteGoalResult.Deleted

            is ApiOutcome.Rejected ->
                if (outcome.error.code == CODE_GOAL_NOT_FOUND) {
                    DeleteGoalResult.NotFound
                } else {
                    DeleteGoalResult.Failed(RequestFailure.SERVER)
                }

            is ApiOutcome.Failed -> DeleteGoalResult.Failed(outcome.failure)
        }

    private suspend fun save(
        sent: List<TargetInput>,
        call: suspend () -> Response<GoalDto>
    ): SaveGoalResult = when (val outcome = caller.execute(call)) {
        is ApiOutcome.Success -> outcome.body.toDomain()?.let { SaveGoalResult.Saved(it) }
            ?: SaveGoalResult.Failed(RequestFailure.SERVER)

        is ApiOutcome.Rejected -> when {
            outcome.error.code == CODE_GOAL_NOT_FOUND -> SaveGoalResult.NotFound

            else -> outcome.error.toRejection(sent)?.let { SaveGoalResult.Rejected(it) }
                ?: SaveGoalResult.Failed(RequestFailure.SERVER)
        }

        is ApiOutcome.Failed -> SaveGoalResult.Failed(outcome.failure)
    }

    private fun TargetInput.toDto() = TargetRequestDto(cardId, quantity, priority.apiValue)

    // A goal or a card with a kind or priority the app does not know cannot be shown: it is left out.
    // Without a progress in the answer, nothing counts as reached: no success is invented.
    private fun GoalSummaryDto.toDomain(): GoalSummary? = GoalKind.fromApi(kind)?.let {
        GoalSummary(
            id = id,
            name = name,
            kind = it,
            setName = setName,
            targetCount = targetCount,
            progress = progress?.toDomain() ?: GoalProgress(0, targetCount),
            secretProgress = secretProgress?.toDomain()
        )
    }

    private fun GoalProgressDto.toDomain() = GoalProgress(
        completed = completed,
        total = total,
        acquired = acquired,
        target = target,
        missing = missing ?: (target - acquired).coerceAtLeast(0)
    )

    private fun GoalDto.toDomain(): Goal? = GoalKind.fromApi(kind)?.let {
        Goal(
            id = id,
            name = name,
            kind = it,
            setId = setId,
            setName = setName,
            targets = targets.mapNotNull { target -> target.toDomain() },
            // The server's calculation is shown; the app only computes it when the server gave none.
            serverProgress = progress?.toDomain(),
            serverSecretProgress = secretProgress?.toDomain()
        )
    }

    private fun GoalTargetDto.toDomain(): GoalTarget? = Priority.fromApi(priority)?.let {
        GoalTarget(
            card = card.toDomain(),
            targetQuantity = targetQuantity,
            priority = it,
            owned = owned,
            isSecret = isSecret == true
        )
    }

    private companion object {
        const val CODE_GOAL_NOT_FOUND = "GOAL_NOT_FOUND"
        val TARGET_FIELD = Regex("""targets\[(\d+)]\.(\w+)""")

        /** Field errors of a 400 answer, or null when none is one the user can fix. */
        fun ApiErrorDto.toRejection(sent: List<TargetInput>): GoalRejection? {
            var name: NameError? = null
            var set: SetError? = null
            val targets = linkedMapOf<String, TargetError>()
            errors.forEach { fieldError ->
                val match = TARGET_FIELD.matchEntire(fieldError.field)
                when {
                    fieldError.field == "name" -> name = name ?: nameError(fieldError.code)

                    fieldError.field == "setId" -> set = set ?: setError(fieldError.code)

                    match != null -> {
                        val cardId = match.groupValues[1].toIntOrNull()?.let(
                            sent::getOrNull
                        )?.cardId
                        val error = targetError(match.groupValues[2], fieldError.code)
                        if (cardId != null) targets.putIfAbsent(cardId, error)
                    }
                }
            }
            return GoalRejection(name, set, targets)
                .takeIf { name != null || set != null || targets.isNotEmpty() }
        }

        fun nameError(code: String) =
            NameError.entries.firstOrNull { it.name == code } ?: NameError.REQUIRED

        fun setError(code: String) =
            SetError.entries.firstOrNull { it.name == code } ?: SetError.NOT_FOUND

        fun targetError(field: String, code: String): TargetError = when {
            code == "DUPLICATE_CARD" -> TargetError.Duplicate

            field == "cardId" -> TargetError.CardNotFound

            field == "priority" -> TargetError.InvalidPriority

            else -> TargetError.Quantity(
                QuantityError.entries.firstOrNull { it.name == code } ?: QuantityError.NOT_POSITIVE
            )
        }
    }
}
