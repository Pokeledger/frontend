package ca.cstjean.pokeledger.ui.goals

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.goals.DeleteGoalResult
import ca.cstjean.pokeledger.domain.goals.Goal
import ca.cstjean.pokeledger.domain.goals.GoalDraft
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import ca.cstjean.pokeledger.domain.goals.GoalRepository
import ca.cstjean.pokeledger.domain.goals.GoalResult
import ca.cstjean.pokeledger.domain.goals.GoalSummary
import ca.cstjean.pokeledger.domain.goals.GoalTarget
import ca.cstjean.pokeledger.domain.goals.GoalsResult
import ca.cstjean.pokeledger.domain.goals.MissingResult
import ca.cstjean.pokeledger.domain.goals.Priority
import ca.cstjean.pokeledger.domain.goals.SaveGoalResult
import ca.cstjean.pokeledger.domain.goals.SetOption
import ca.cstjean.pokeledger.domain.goals.SetOptionsResult
import ca.cstjean.pokeledger.domain.goals.TargetInput
import ca.cstjean.pokeledger.ui.addcard.Hold
import ca.cstjean.pokeledger.ui.addcard.card

fun target(
    card: CatalogCard = card(),
    quantity: Int = 2,
    priority: Priority = Priority.HIGH,
    owned: Int = 0,
    isSecret: Boolean = false
) = GoalTarget(card, quantity, priority, owned, isSecret)

@Suppress("LongParameterList") // A test builder: every field has a default.
fun goal(
    id: String = "g1",
    name: String = "Ma wishlist",
    kind: GoalKind = GoalKind.WISHLIST,
    setId: String? = null,
    setName: String? = null,
    targets: List<GoalTarget> = listOf(target())
) = Goal(id, name, kind, setId, setName, targets)

@Suppress("LongParameterList") // A test builder: every field has a default.
fun summary(
    id: String = "g1",
    name: String = "Ma wishlist",
    kind: GoalKind = GoalKind.WISHLIST,
    setName: String? = null,
    count: Int = 1,
    completed: Int = 0
) = GoalSummary(id, name, kind, setName, count, GoalProgress(completed, count))

val setOptions =
    listOf(SetOption("151", "151"), SetOption("prismatic-evolutions", "Prismatic Evolutions"))

class FakeGoalRepository : GoalRepository {
    var listResult: GoalsResult = GoalsResult.Success(emptyList())
    var getResult: GoalResult = GoalResult.Success(goal())
    var setsResult: SetOptionsResult = SetOptionsResult.Success(setOptions)
    var saveResult: SaveGoalResult = SaveGoalResult.Saved(goal())
    var deleteResult: DeleteGoalResult = DeleteGoalResult.Deleted
    var missingResult: MissingResult = MissingResult.Success(emptyList())
    var missingCalls = 0
        private set

    val created = mutableListOf<GoalDraft>()
    val updated = mutableListOf<Triple<String, String, List<TargetInput>>>()
    val deleted = mutableListOf<String>()
    var listCalls = 0
        private set
    var setsCalls = 0
        private set

    private val listHold = Hold<GoalsResult>()
    private val saveHold = Hold<SaveGoalResult>()
    private val deleteHold = Hold<DeleteGoalResult>()

    fun holdList() = listHold.arm()

    fun answerList(result: GoalsResult) = listHold.release(result)

    fun holdSave() = saveHold.arm()

    fun answerSave(result: SaveGoalResult) = saveHold.release(result)

    fun holdDelete() = deleteHold.arm()

    fun answerDelete(result: DeleteGoalResult) = deleteHold.release(result)

    override suspend fun list(): GoalsResult {
        listCalls++
        return listHold.awaitOr { listResult }
    }

    override suspend fun missing(): MissingResult {
        missingCalls++
        return missingResult
    }

    override suspend fun get(id: String): GoalResult = getResult

    override suspend fun setOptions(): SetOptionsResult {
        setsCalls++
        return setsResult
    }

    override suspend fun create(draft: GoalDraft): SaveGoalResult {
        created += draft
        return saveHold.awaitOr { saveResult }
    }

    override suspend fun update(
        id: String,
        name: String,
        targets: List<TargetInput>
    ): SaveGoalResult {
        updated += Triple(id, name, targets)
        return saveHold.awaitOr { saveResult }
    }

    override suspend fun delete(id: String): DeleteGoalResult {
        deleted += id
        return deleteHold.awaitOr { deleteResult }
    }
}
