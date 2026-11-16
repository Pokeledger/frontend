package ca.cstjean.pokeledger.ui.binders

import ca.cstjean.pokeledger.domain.binders.AddToBinderResult
import ca.cstjean.pokeledger.domain.binders.Binder
import ca.cstjean.pokeledger.domain.binders.BinderEntry
import ca.cstjean.pokeledger.domain.binders.BinderRepository
import ca.cstjean.pokeledger.domain.binders.BinderResult
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.binders.BinderSummary
import ca.cstjean.pokeledger.domain.binders.BindersResult
import ca.cstjean.pokeledger.domain.binders.DeleteBinderResult
import ca.cstjean.pokeledger.domain.binders.RemoveFromBinderResult
import ca.cstjean.pokeledger.domain.binders.ReorderResult
import ca.cstjean.pokeledger.domain.binders.SaveBinderResult
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.Hold
import ca.cstjean.pokeledger.ui.addcard.card

@Suppress("LongParameterList") // A test builder: every field has a default.
fun entry(
    id: String = "e1",
    cardId: String = "eevee",
    name: String = "Eevee",
    finish: Finish = Finish.HOLO,
    quantity: Int = 1,
    position: Int = 1
) = BinderEntry(
    id = id,
    possession = Possession("p-$id", card(cardId, name), finish, quantity),
    position = position
)

fun binder(
    id: String = "b1",
    name: String = "Famille Évoli",
    sort: BinderSort = BinderSort.CUSTOM,
    entries: List<BinderEntry> = listOf(
        entry("e1", "eevee", "Eevee", position = 1),
        entry("e2", "vaporeon", "Vaporeon", Finish.NORMAL, position = 2),
        entry("e3", "jolteon", "Jolteon", Finish.NORMAL, position = 3)
    )
) = Binder(id, name, sort, entries)

fun summary(
    id: String = "b1",
    name: String = "Famille Évoli",
    count: Int = 3,
    possessionIds: Set<String> = emptySet()
) = BinderSummary(id, name, count, possessionIds)

class FakeBinderRepository : BinderRepository {
    var listResult: BindersResult = BindersResult.Success(emptyList())
    var getResult: BinderResult = BinderResult.Success(binder())
    var saveResult: SaveBinderResult = SaveBinderResult.Saved(summary())
    var deleteResult: DeleteBinderResult = DeleteBinderResult.Deleted
    var addResult: AddToBinderResult = AddToBinderResult.Added
    var removeResult: RemoveFromBinderResult = RemoveFromBinderResult.Removed
    var reorderResult: ReorderResult? = null

    val listCards = mutableListOf<String?>()
    val listNames = mutableListOf<String?>()
    val getCalls = mutableListOf<Pair<String, BinderSort>>()
    val created = mutableListOf<String>()
    val renamed = mutableListOf<Pair<String, String>>()
    val colors = mutableListOf<String?>()
    val deleted = mutableListOf<String>()
    val added = mutableListOf<Pair<String, String>>()
    val removed = mutableListOf<Pair<String, String>>()
    val reordered = mutableListOf<Pair<String, List<String>>>()

    private val listHold = Hold<BindersResult>()
    private val getHold = Hold<BinderResult>()
    private val saveHold = Hold<SaveBinderResult>()
    private val deleteHold = Hold<DeleteBinderResult>()
    private val addHold = Hold<AddToBinderResult>()
    private val removeHold = Hold<RemoveFromBinderResult>()
    private val reorderHold = Hold<ReorderResult>()

    fun holdList() = listHold.arm()

    fun answerList(result: BindersResult) = listHold.release(result)

    fun holdGet() = getHold.arm()

    fun answerGet(result: BinderResult) = getHold.release(result)

    fun holdSave() = saveHold.arm()

    fun answerSave(result: SaveBinderResult) = saveHold.release(result)

    fun holdDelete() = deleteHold.arm()

    fun answerDelete(result: DeleteBinderResult) = deleteHold.release(result)

    fun holdAdd() = addHold.arm()

    fun answerAdd(result: AddToBinderResult) = addHold.release(result)

    fun holdRemove() = removeHold.arm()

    fun answerRemove(result: RemoveFromBinderResult) = removeHold.release(result)

    fun holdReorder() = reorderHold.arm()

    fun answerReorder(result: ReorderResult) = reorderHold.release(result)

    override suspend fun list(cardId: String?, name: String?): BindersResult {
        listCards += cardId
        listNames += name
        return listHold.awaitOr { listResult }
    }

    override suspend fun get(id: String, sort: BinderSort): BinderResult {
        getCalls += id to sort
        return getHold.awaitOr { getResult }
    }

    override suspend fun create(name: String, color: String?): SaveBinderResult {
        created += name
        return saveHold.awaitOr { saveResult }
    }

    override suspend fun update(
        binder: BinderSummary,
        name: String,
        color: String?
    ): SaveBinderResult {
        renamed += binder.id to name
        colors += color
        return saveHold.awaitOr { saveResult }
    }

    override suspend fun delete(id: String): DeleteBinderResult {
        deleted += id
        return deleteHold.awaitOr { deleteResult }
    }

    override suspend fun add(
        binderId: String,
        possessionId: String,
        revision: Int
    ): AddToBinderResult {
        added += binderId to possessionId
        return addHold.awaitOr { addResult }
    }

    override suspend fun remove(
        binderId: String,
        possessionId: String,
        revision: Int
    ): RemoveFromBinderResult {
        removed += binderId to possessionId
        return removeHold.awaitOr { removeResult }
    }

    override suspend fun reorder(
        binderId: String,
        entryIds: List<String>,
        revision: Int
    ): ReorderResult {
        reordered += binderId to entryIds
        return reorderHold.awaitOr {
            reorderResult ?: ReorderResult.Saved(
                binder(
                    entries = entryIds.mapIndexed { i, id ->
                        entry(id, position = i + 1)
                    }
                )
            )
        }
    }
}
