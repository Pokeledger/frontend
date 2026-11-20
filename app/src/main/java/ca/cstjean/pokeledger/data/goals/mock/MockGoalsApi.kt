package ca.cstjean.pokeledger.data.goals.mock

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData.isSecret
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockUserData
import ca.cstjean.pokeledger.data.common.mock.StoredGoal
import ca.cstjean.pokeledger.data.goals.remote.DeletedGoalDto
import ca.cstjean.pokeledger.data.goals.remote.GoalCreateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalDto
import ca.cstjean.pokeledger.data.goals.remote.GoalListDto
import ca.cstjean.pokeledger.data.goals.remote.GoalProgressDto
import ca.cstjean.pokeledger.data.goals.remote.GoalSummaryDto
import ca.cstjean.pokeledger.data.goals.remote.GoalTargetDto
import ca.cstjean.pokeledger.data.goals.remote.GoalUpdateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalsApi
import ca.cstjean.pokeledger.data.goals.remote.MissingCardDto
import ca.cstjean.pokeledger.data.goals.remote.MissingCardListDto
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi.Companion.cardOf
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi.Companion.ownedByCard
import ca.cstjean.pokeledger.domain.goals.Goal
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import ca.cstjean.pokeledger.domain.goals.GoalRules
import ca.cstjean.pokeledger.domain.goals.GoalTarget
import ca.cstjean.pokeledger.domain.goals.Priority
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Simulated goals service, enabled by `pokeledger.mock.goals=true`. The goals belong to
 * the signed-in account and are kept by [MockServer]; the quantity owned and the progress are read from the
 * simulated inventory at each request (RM-GOL-12), so adding a wanted card raises the progress. It applies
 * the rules of docs/api/goals-contract.md: a card appears once in a goal, a set goal starts with the base cards of its
 * extension, including secrets counted separately. Invalid requests change nothing; no session answers `401`.
 * Naming a goal
 * `offline`, `servererror`, `toomany` or `unauthorized` makes the save fail like that.
 */
@Suppress("TooManyFunctions") // One simulated service: a function per route and per rule.
class MockGoalsApi(
    private val json: Json,
    private val server: MockServer,
    private val latencyMillis: Long
) : GoalsApi {
    private val responses = MockResponses(json)

    @Inject
    constructor(json: Json, server: MockServer) : this(json, server, DEFAULT_LATENCY_MILLIS)

    internal fun withoutLatency(): MockGoalsApi = if (latencyMillis ==
        0L
    ) {
        this
    } else {
        MockGoalsApi(json, server, 0)
    }

    override suspend fun listGoals(): Response<GoalListDto> {
        val identity = server.currentIdentity()
        delay(latencyMillis)
        return server.asUser(identity, persist = false) { data ->
            val owned = data.ownedByCard()
            val items = data.goals.sortedBy {
                it.name.lowercase()
            }.map { data.summaryOf(it, owned) }
            Response.success(GoalListDto(items))
        } ?: unauthorized()
    }

    override suspend fun missingCards(): Response<MissingCardListDto> {
        val identity = server.currentIdentity()
        delay(latencyMillis)
        return server.asUser(identity, persist = false) { data ->
            val owned = data.ownedByCard()
            val goals = data.goals.map { data.dtoOf(it, owned).toGoal() }
            val items = GoalRules.missingCards(goals).mapNotNull { missing ->
                data.cardOf(missing.card.id)?.let { card ->
                    MissingCardDto(
                        card,
                        missing.missing,
                        missing.priority.apiValue,
                        missing.goalCount
                    )
                }
            }
            Response.success(MissingCardListDto(items))
        } ?: unauthorized()
    }

    override suspend fun getGoal(id: String, sort: String): Response<GoalDto> {
        val identity = server.currentIdentity()
        delay(latencyMillis)
        return server.asUser(identity, persist = false) { data ->
            data.goals.firstOrNull { it.id == id }
                ?.let { Response.success(data.dtoOf(it, data.ownedByCard())) }
                ?: notFound()
        } ?: unauthorized()
    }

    override suspend fun createGoal(body: GoalCreateRequestDto): Response<GoalDto> {
        val identity = server.currentIdentity()
        delay(latencyMillis)
        return scenarioFailure(body.name) ?: server.asUser(identity) { data -> data.create(body) }
            ?: unauthorized()
    }

    private fun MockUserData.create(body: GoalCreateRequestDto): Response<GoalDto> {
        val kind = GoalKind.fromApi(body.kind)
        val setName = body.setId?.let { setNameOf(it) }
        val errors = buildList {
            addAll(nameErrors(body.name))
            if (kind == null) add("kind" to "INVALID")
            if (kind == GoalKind.SET && body.setId == null) add("setId" to "REQUIRED")
            if (kind == GoalKind.SET && body.setId != null && setName == null) {
                add("setId" to "NOT_FOUND")
            }
            addAll(targetErrors(body.targets))
            if (Priority.fromApi(body.defaultPriority) == null) add("defaultPriority" to "INVALID")
        }
        if (errors.isNotEmpty() || kind == null) return invalid(errors)
        val stored = StoredGoal(
            id = UUID.randomUUID().toString(),
            name = body.name.trim(),
            kind = kind.apiValue,
            setId = body.setId.takeIf { kind == GoalKind.SET },
            targets = expand(kind, body)
        )
        goals += stored
        return Response.success(HTTP_CREATED, dtoOf(stored, ownedByCard()))
    }

    // All cards of the extension, secrets included; explicit entries replace the defaults.
    private fun MockUserData.expand(
        kind: GoalKind,
        body: GoalCreateRequestDto
    ): List<TargetRequestDto> {
        if (kind != GoalKind.SET) return body.targets
        val priority = Priority.fromApi(body.defaultPriority) ?: Priority.MEDIUM
        val base = (if (remoteCatalog) remoteCards.values else MockCatalogData.cards)
            .filter { it.setId == body.setId }
            .map { TargetRequestDto(it.id, 1, priority.apiValue) }
        val explicit = body.targets.map { it.cardId }.toSet()
        return base.filterNot { it.cardId in explicit } + body.targets
    }

    override suspend fun updateGoal(id: String, body: GoalUpdateRequestDto): Response<GoalDto> {
        val identity = server.currentIdentity()
        delay(latencyMillis)
        scenarioFailure<GoalDto>(body.name)?.let { return it }
        return server.asUser(identity) { data ->
            val errors = nameErrors(body.name) + data.targetErrors(body.targets)
            val index = data.goals.indexOfFirst { it.id == id }
            when {
                index < 0 -> notFound()

                errors.isNotEmpty() -> invalid(errors)

                else -> {
                    val updated =
                        data.goals[index].copy(name = body.name.trim(), targets = body.targets)
                    data.goals[index] = updated
                    Response.success(data.dtoOf(updated, data.ownedByCard()))
                }
            }
        } ?: unauthorized()
    }

    override suspend fun deleteGoal(id: String): Response<DeletedGoalDto> {
        val identity = server.currentIdentity()
        delay(latencyMillis)
        return server.asUser(identity) { data ->
            if (data.goals.removeAll { it.id == id }) {
                Response.success(DeletedGoalDto(id))
            } else {
                notFound()
            }
        } ?: unauthorized()
    }

    private fun nameErrors(name: String): List<Pair<String, String>> = when {
        name.isBlank() -> listOf("name" to "REQUIRED")
        name.trim().length > GoalRules.NAME_MAX -> listOf("name" to "TOO_LONG")
        else -> emptyList()
    }

    // One code per field of each entry, in the position order of the request (docs: targets[i].field).
    private fun MockUserData.targetErrors(
        targets: List<TargetRequestDto>
    ): List<Pair<String, String>> {
        val seen = mutableSetOf<String>()
        return targets.flatMapIndexed { index, target ->
            buildList {
                val prefix = "targets[$index]"
                when {
                    cardOf(target.cardId) == null -> add("$prefix.cardId" to "CARD_NOT_FOUND")
                    !seen.add(target.cardId) -> add("$prefix.cardId" to "DUPLICATE_CARD")
                }
                if (target.targetQuantity <= 0) add("$prefix.targetQuantity" to "NOT_POSITIVE")
                if (Priority.fromApi(target.priority) == null) add("$prefix.priority" to "INVALID")
            }
        }
    }

    private fun MockUserData.summaryOf(
        stored: StoredGoal,
        owned: Map<String, Int>
    ): GoalSummaryDto {
        val full = dtoOf(stored, owned)
        return GoalSummaryDto(
            id = full.id,
            name = full.name,
            kind = full.kind,
            setId = full.setId,
            setName = full.setName,
            targetCount = full.targets.size,
            progress = full.progress,
            secretProgress = full.secretProgress
        )
    }

    private fun MockUserData.setNameOf(id: String): String? = if (remoteCatalog) {
        remoteCards.values.firstOrNull { it.setId == id }?.setName
    } else {
        MockCatalogData.sets.firstOrNull { it.id == id && it.supported }?.name
    }

    private fun MockUserData.dtoOf(stored: StoredGoal, owned: Map<String, Int>): GoalDto {
        // Existing set goals also receive newly included secrets, without a write during a read.
        val explicit = stored.targets.map { it.cardId }.toSet()
        val secrets = (if (remoteCatalog) remoteCards.values else MockCatalogData.cards)
            .filter {
                stored.kind == GoalKind.SET.apiValue && it.setId == stored.setId &&
                    it.isSecret() &&
                    it.id !in explicit
            }
            .map { TargetRequestDto(it.id, 1, Priority.MEDIUM.apiValue) }
        val targets = (stored.targets + secrets).mapNotNull { target ->
            cardOf(target.cardId)?.let { card ->
                GoalTargetDto(
                    card = card,
                    targetQuantity = target.targetQuantity,
                    priority = target.priority,
                    owned = owned[card.id] ?: 0,
                    isSecret = card.isSecret()
                )
            }
        }.sortedWith(byNumber)
        val dto = GoalDto(
            id = stored.id,
            name = stored.name,
            kind = stored.kind,
            setId = stored.setId,
            setName = stored.setId?.let { setNameOf(it) },
            targets = targets
        )
        val goal = dto.toGoal()
        return dto.copy(
            progress = goal.progress.toDto(),
            secretProgress = goal.secretProgress?.toDto()
        )
    }

    private fun <T> notFound(): Response<T> =
        responses.error(MockResponses.HTTP_NOT_FOUND, "GOAL_NOT_FOUND")

    private fun <T> unauthorized(): Response<T> =
        responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")

    @Suppress("SpreadOperator") // A handful of field errors, in a mock.
    private fun <T> invalid(errors: List<Pair<String, String>>): Response<T> = responses.error(
        MockResponses.HTTP_BAD_REQUEST,
        "VALIDATION_FAILED",
        *errors.toTypedArray()
    )

    private fun <T> scenarioFailure(name: String): Response<T>? = when (name.trim().lowercase()) {
        MockCatalogData.OFFLINE -> throw IOException("Simulated failure")

        MockCatalogData.SERVER_ERROR ->
            responses.error(MockResponses.HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")

        MockCatalogData.TOO_MANY_REQUESTS ->
            responses.error(MockResponses.HTTP_TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS")

        MockCatalogData.UNAUTHORIZED -> unauthorized()

        else -> null
    }

    private companion object {
        /**
         * By extension, then the printed number (numeric part first, then as written), then id; the cards
         * without extension or number come last.
         */
        val byNumber: Comparator<GoalTargetDto> = compareBy<GoalTargetDto>(
            { it.card.setId == null },
            { it.card.setId },
            { it.card.number == null },
            { it.card.number?.takeWhile(Char::isDigit)?.toIntOrNull() ?: Int.MAX_VALUE },
            { it.card.number },
            { it.card.id }
        )

        const val DEFAULT_LATENCY_MILLIS = 450L
        const val HTTP_CREATED = 201

        fun GoalProgress.toDto() = GoalProgressDto(completed, total, acquired, target, missing)

        // The progress rule is the domain's, so the mock and the screen never disagree.
        fun GoalDto.toGoal() = Goal(
            id = id,
            name = name,
            kind = GoalKind.fromApi(kind) ?: GoalKind.CUSTOM,
            setId = setId,
            setName = setName,
            targets = targets.map {
                GoalTarget(
                    card = it.card.toDomain(),
                    targetQuantity = it.targetQuantity,
                    priority = Priority.fromApi(it.priority) ?: Priority.MEDIUM,
                    owned = it.owned,
                    isSecret = it.isSecret == true
                )
            }
        )
    }
}
