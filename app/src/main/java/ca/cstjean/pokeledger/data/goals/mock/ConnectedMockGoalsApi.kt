package ca.cstjean.pokeledger.data.goals.mock

import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.common.coreV1Response
import ca.cstjean.pokeledger.data.common.mock.MockIdentity
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.requiredBody
import ca.cstjean.pokeledger.data.goals.remote.DeletedGoalDto
import ca.cstjean.pokeledger.data.goals.remote.GoalCreateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalDto
import ca.cstjean.pokeledger.data.goals.remote.GoalListDto
import ca.cstjean.pokeledger.data.goals.remote.GoalUpdateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalsApi
import ca.cstjean.pokeledger.data.goals.remote.MissingCardListDto
import ca.cstjean.pokeledger.data.goals.remote.PreparedGoalReads
import ca.cstjean.pokeledger.data.inventory.remote.CoreV1InventoryApi
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response

/** Goals remain simulated; each list/detail opening refreshes real quantities exactly once. */
class ConnectedMockGoalsApi(
    mock: GoalsApi,
    private val catalog: CoreV1CatalogApi,
    private val inventory: CoreV1InventoryApi,
    private val server: MockServer,
    private val changes: InventoryChanges = InventoryChanges()
) : GoalsApi by mock,
    PreparedGoalReads {
    private val mock = (mock as? MockGoalsApi)?.withoutLatency() ?: mock
    private val lock = Mutex()
    private var prepared: Stamp? = null

    override suspend fun listGoals(): Response<GoalListDto> = synced(skipEmpty = true) {
        mock.listGoals()
    }
    override suspend fun missingCards(): Response<MissingCardListDto> = synced(skipEmpty = true) {
        mock.missingCards()
    }
    override suspend fun getGoal(id: String, sort: String): Response<GoalDto> =
        synced(goalId = id) { mock.getGoal(id, sort) }
    override suspend fun getPreparedGoal(id: String): Response<GoalDto> =
        synced(goalId = id, fresh = false) { mock.getGoal(id) }
    override suspend fun createGoal(body: GoalCreateRequestDto): Response<GoalDto> = synced(
        references = References(body.targets.map { it.cardId }.toSet(), setOfNotNull(body.setId))
    ) { mock.createGoal(body) }
    override suspend fun updateGoal(id: String, body: GoalUpdateRequestDto): Response<GoalDto> =
        synced(
            references = References(body.targets.map { it.cardId }.toSet(), emptySet())
        ) { mock.updateGoal(id, body) }
    override suspend fun deleteGoal(id: String): Response<DeletedGoalDto> = mock.deleteGoal(id)

    private suspend fun <T> synced(
        goalId: String? = null,
        fresh: Boolean = true,
        skipEmpty: Boolean = false,
        references: References? = null,
        call: suspend () -> Response<T>
    ): Response<T> = coreV1Response {
        val identity = server.currentIdentity()
        val empty =
            skipEmpty && server.asUser(identity, persist = false) { it.goals.isEmpty() } == true
        if (!empty) {
            lock.withLock {
                val stamp = Stamp(identity, changes.version, catalog.revision)
                if (fresh || prepared != stamp) {
                    prepared = null
                    prepare(identity, goalId, references)
                    prepared = stamp
                }
            }
        }
        checkIdentity(identity)
        val result = call().requiredBody()
        checkIdentity(identity)
        result
    }

    private suspend fun prepare(identity: MockIdentity?, goalId: String?, explicit: References?) {
        inventory.syncForMocks()
        checkIdentity(identity)
        val refs = server.asUser(identity, persist = false) { data ->
            val goals = data.goals.filter { goalId == null || it.id == goalId }
            val ids = explicit?.cards ?: goals.flatMap { it.targets }.map { it.cardId }.toSet()
            val missing = ids.filterNot { it in data.remoteCards }.toSet()
            val sets = explicit?.sets ?: goals.filter { goal ->
                goal.targets.any { it.cardId in missing }
            }.mapNotNull { it.setId }.toSet()
            References(missing, sets)
        } ?: References(emptySet(), emptySet())
        val metadata = catalog.metadataForGoals(refs.cards, refs.sets)
        checkIdentity(identity)
        server.asUser(identity, persist = false) { data ->
            data.remoteCatalog = true
            data.remoteCards.putAll(metadata.associateBy { it.id })
        }
    }

    private fun checkIdentity(identity: MockIdentity?) {
        if (server.currentIdentity() != identity) throw CancellationException("Session changed")
    }
    private data class References(val cards: Set<String>, val sets: Set<String>)
    private data class Stamp(
        val identity: MockIdentity?,
        val inventoryVersion: Long,
        val catalogVersion: Long
    )
}
