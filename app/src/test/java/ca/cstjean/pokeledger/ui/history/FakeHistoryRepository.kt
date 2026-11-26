package ca.cstjean.pokeledger.ui.history

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.history.CardMovement
import ca.cstjean.pokeledger.domain.history.HistoryCard
import ca.cstjean.pokeledger.domain.history.HistoryEvent
import ca.cstjean.pokeledger.domain.history.HistoryPage
import ca.cstjean.pokeledger.domain.history.HistoryQuery
import ca.cstjean.pokeledger.domain.history.HistoryRepository
import ca.cstjean.pokeledger.domain.history.HistoryResult
import ca.cstjean.pokeledger.domain.history.ImportEvent
import ca.cstjean.pokeledger.domain.history.ImportSummary
import ca.cstjean.pokeledger.domain.history.MovementKind
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred

private val BASE: Instant = Instant.parse("2026-11-10T12:00:00Z")

@Suppress("LongParameterList") // A test fixture: every field has a default.
fun movement(
    id: Int,
    kind: MovementKind = MovementKind.ACQUISITION,
    name: String = "Eevee",
    delta: Int = 1,
    finish: Finish = Finish.HOLO,
    previousFinish: Finish? = null,
    setName: String? = "151",
    number: String? = "133",
    scanned: Boolean = false
): HistoryEvent = CardMovement(
    id = id,
    occurredAt = BASE.minusSeconds(id * 60L),
    kind = kind,
    card = HistoryCard("c$id", name, setName, number),
    finish = finish,
    previousFinish = previousFinish,
    quantityDelta = delta,
    scanned = scanned
)

fun importEvent(id: Int, summary: ImportSummary = ImportSummary(214, 160, 40, 3)): HistoryEvent =
    ImportEvent(id, BASE.minusSeconds(id * 60L), summary)

/** Answers each reading with the next result of [answers]; keeps the cursors it was asked for. */
class FakeHistoryRepository(vararg answers: HistoryResult) : HistoryRepository {
    private val queue = ArrayDeque(answers.toList())
    val cursors = mutableListOf<String?>()
    val queries = mutableListOf<HistoryQuery>()

    /** When set, the next reading waits for it, to look at the state "while it runs". */
    var gate: CompletableDeferred<Unit>? = null

    fun enqueue(result: HistoryResult) = queue.addLast(result)

    override suspend fun events(cursor: String?, query: HistoryQuery): HistoryResult {
        cursors += cursor
        queries += query
        gate?.await()
        return queue.removeFirst()
    }
}

fun success(vararg events: HistoryEvent, next: String? = null) =
    HistoryResult.Success(HistoryPage(events.toList(), next))
