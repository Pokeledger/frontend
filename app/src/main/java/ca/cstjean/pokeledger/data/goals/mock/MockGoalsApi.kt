package ca.cstjean.pokeledger.data.goals.mock

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.goals.remote.DeletedGoalDto
import ca.cstjean.pokeledger.data.goals.remote.GoalCreateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalDto
import ca.cstjean.pokeledger.data.goals.remote.GoalListDto
import ca.cstjean.pokeledger.data.goals.remote.GoalSummaryDto
import ca.cstjean.pokeledger.data.goals.remote.GoalTargetDto
import ca.cstjean.pokeledger.data.goals.remote.GoalUpdateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalsApi
import ca.cstjean.pokeledger.data.goals.remote.SetOptionDto
import ca.cstjean.pokeledger.data.goals.remote.SetOptionListDto
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalRules
import ca.cstjean.pokeledger.domain.goals.Priority
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Simulated goals service, enabled by `pokeledger.mock.goals=true` (debug builds only). It keeps the goals
 * in memory, lost when the app closes, and applies the rules of goals-contract.md: a card appears once in a
 * goal, a set goal starts with the base cards of its extension (secret cards stay out), invalid requests
 * change nothing. The quantity owned is read from the inventory API, so it follows the cards the user adds.
 * Naming a goal `offline`, `servererror`, `toomany` or `unauthorized` makes the save fail like that.
 * Delete this package once the real service is deployed.
 */
@Suppress("TooManyFunctions") // One simulated service: a function per route and per rule.
class MockGoalsApi(
    private val json: Json,
    private val inventory: InventoryApi,
    private val latencyMillis: Long
) : GoalsApi {
    private val responses = MockResponses(json)
    private val lock = Mutex()
    private val goals = mutableListOf<StoredGoal>()

    @Inject
    constructor(json: Json, inventory: InventoryApi) : this(json, inventory, DEFAULT_LATENCY_MILLIS)

    private data class StoredGoal(
        val id: String,
        val name: String,
        val kind: GoalKind,
        val setId: String?,
        val targets: List<TargetRequestDto>
    )

    override suspend fun listGoals(): Response<GoalListDto> {
        delay(latencyMillis)
        return lock.withLock {
            val items = goals.sortedBy { it.name.lowercase() }.map { it.toSummary() }
            Response.success(GoalListDto(items))
        }
    }

    override suspend fun setOptions(): Response<SetOptionListDto> {
        delay(latencyMillis)
        return Response.success(
            SetOptionListDto(
                knownSets().map {
                    SetOptionDto(it.first, it.second)
                }
            )
        )
    }

    override suspend fun getGoal(id: String): Response<GoalDto> {
        delay(latencyMillis)
        val stored = lock.withLock { goals.firstOrNull { it.id == id } }
            ?: return notFound()
        return Response.success(stored.toDto(ownedByCard()))
    }

    override suspend fun createGoal(body: GoalCreateRequestDto): Response<GoalDto> {
        delay(latencyMillis)
        return scenarioFailure(body.name) ?: create(body)
    }

    private suspend fun create(body: GoalCreateRequestDto): Response<GoalDto> {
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
        return if (errors.isNotEmpty() || kind == null) {
            invalid(errors)
        } else {
            store(kind, body)
        }
    }

    private suspend fun store(kind: GoalKind, body: GoalCreateRequestDto): Response<GoalDto> =
        lock.withLock {
            val stored = StoredGoal(
                id = UUID.randomUUID().toString(),
                name = body.name.trim(),
                kind = kind,
                setId = body.setId.takeIf { kind == GoalKind.SET },
                targets = expand(kind, body)
            )
            goals += stored
            Response.success(HTTP_CREATED, stored.toDto(ownedByCard()))
        }

    // A set goal starts with the base cards of its extension; explicit entries replace the defaults.
    private fun expand(kind: GoalKind, body: GoalCreateRequestDto): List<TargetRequestDto> {
        if (kind != GoalKind.SET) return body.targets
        val priority = Priority.fromApi(body.defaultPriority) ?: Priority.MEDIUM
        val base = MockCatalogData.cards
            .filter { slug(it.setName) == body.setId && !it.isSecret() }
            .map { TargetRequestDto(it.id, 1, priority.apiValue) }
        val explicit = body.targets.map { it.cardId }.toSet()
        return base.filterNot { it.cardId in explicit } + body.targets
    }

    override suspend fun updateGoal(id: String, body: GoalUpdateRequestDto): Response<GoalDto> {
        delay(latencyMillis)
        scenarioFailure<GoalDto>(body.name)?.let { return it }
        val errors = nameErrors(body.name) + targetErrors(body.targets)
        return lock.withLock {
            val index = goals.indexOfFirst { it.id == id }
            when {
                index < 0 -> notFound()

                errors.isNotEmpty() -> invalid(errors)

                else -> {
                    val updated = goals[index].copy(name = body.name.trim(), targets = body.targets)
                    goals[index] = updated
                    Response.success(updated.toDto(ownedByCard()))
                }
            }
        }
    }

    override suspend fun deleteGoal(id: String): Response<DeletedGoalDto> {
        delay(latencyMillis)
        return lock.withLock {
            if (goals.removeAll { it.id == id }) {
                Response.success(DeletedGoalDto(id))
            } else {
                notFound()
            }
        }
    }

    private fun nameErrors(name: String): List<Pair<String, String>> = when {
        name.isBlank() -> listOf("name" to "REQUIRED")
        name.trim().length > GoalRules.NAME_MAX -> listOf("name" to "TOO_LONG")
        else -> emptyList()
    }

    // One code per field of each entry, in the position order of the request (docs: targets[i].field).
    private fun targetErrors(targets: List<TargetRequestDto>): List<Pair<String, String>> {
        val seen = mutableSetOf<String>()
        return targets.flatMapIndexed { index, target ->
            buildList {
                val prefix = "targets[$index]"
                when {
                    MockCatalogData.find(target.cardId) == null ->
                        add("$prefix.cardId" to "CARD_NOT_FOUND")

                    !seen.add(target.cardId) -> add("$prefix.cardId" to "DUPLICATE_CARD")
                }
                if (target.targetQuantity <= 0) add("$prefix.targetQuantity" to "NOT_POSITIVE")
                if (Priority.fromApi(target.priority) == null) add("$prefix.priority" to "INVALID")
            }
        }
    }

    // The total owned of each card, in every finish, read from the inventory (all its pages).
    private suspend fun ownedByCard(): Map<String, Int> {
        val owned = mutableMapOf<String, Long>()
        var page = 1
        var more = true
        while (more) {
            val body = inventory.listItems(page, INVENTORY_PAGE_SIZE).body()
            more = body != null && page * body.pageSize < body.total
            body?.items?.forEach { owned.merge(it.card.id, it.quantity.toLong(), Long::plus) }
            page++
        }
        return owned.mapValues { it.value.coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }
    }

    private fun StoredGoal.toSummary() = GoalSummaryDto(
        id = id,
        name = name,
        kind = kind.apiValue,
        setId = setId,
        setName = setId?.let { setNameOf(it) },
        targetCount = targets.size
    )

    private fun StoredGoal.toDto(owned: Map<String, Int>) = GoalDto(
        id = id,
        name = name,
        kind = kind.apiValue,
        setId = setId,
        setName = setId?.let { setNameOf(it) },
        targets = targets.mapNotNull { target ->
            MockCatalogData.find(target.cardId)?.let { card ->
                GoalTargetDto(
                    card = card,
                    targetQuantity = target.targetQuantity,
                    priority = target.priority,
                    owned = owned[card.id] ?: 0,
                    isSecret = card.isSecret()
                )
            }
        }.sortedBy { it.card.name }
    )

    private fun <T> notFound(): Response<T> =
        responses.error(MockResponses.HTTP_NOT_FOUND, "GOAL_NOT_FOUND")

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

        MockCatalogData.UNAUTHORIZED ->
            responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")

        else -> null
    }

    private companion object {
        const val DEFAULT_LATENCY_MILLIS = 600L
        const val HTTP_CREATED = 201
        const val INVENTORY_PAGE_SIZE = 50

        // RM-CAT-05: a secret card is recognised by its rarity (configurable list, to be validated).
        val SECRET_RARITIES = setOf("Rare Secret", "Special Illustration Rare", "Hyper Rare")

        fun CatalogCardDto.isSecret() = rarity in SECRET_RARITIES

        fun slug(name: String?): String? =
            name?.lowercase()?.replace(Regex("[^a-z0-9]+"), "-")?.trim('-')

        // Real extensions of the mock catalog; "Mock" only holds the failure scenarios.
        fun knownSets(): List<Pair<String, String>> = MockCatalogData.cards
            .mapNotNull { card -> card.setName?.takeIf { it != "Mock" } }
            .distinct()
            .sorted()
            .map { slug(it).orEmpty() to it }

        fun setNameOf(id: String): String? = knownSets().firstOrNull { it.first == id }?.second
    }
}
