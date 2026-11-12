package ca.cstjean.pokeledger.data.history

import ca.cstjean.pokeledger.data.history.remote.HistoryEventDto
import ca.cstjean.pokeledger.data.history.remote.HistoryPageDto
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.history.CardMovement
import ca.cstjean.pokeledger.domain.history.HistoryCard
import ca.cstjean.pokeledger.domain.history.HistoryEvent
import ca.cstjean.pokeledger.domain.history.HistoryPage
import ca.cstjean.pokeledger.domain.history.ImportEvent
import ca.cstjean.pokeledger.domain.history.ImportSummary
import ca.cstjean.pokeledger.domain.history.MovementKind
import java.time.Instant
import java.time.format.DateTimeParseException

/** The `type` of the single event of a confirmed import. */
const val IMPORT_TYPE = "import"

fun HistoryPageDto.toDomain() = HistoryPage(items.mapNotNull { it.toDomain() }, nextCursor)

/** An event the app cannot show (unknown type, missing field, unreadable date) is skipped, never a crash. */
fun HistoryEventDto.toDomain(): HistoryEvent? {
    val at = try {
        Instant.parse(occurredAt)
    } catch (_: DateTimeParseException) {
        return null
    }
    if (type == IMPORT_TYPE) {
        return summary?.let {
            ImportEvent(
                id,
                at,
                ImportSummary(it.copiesAdded, it.cardsCreated, it.cardsUpdated, it.unrecognized)
            )
        }
    }
    val kind = MovementKind.fromApi(type) ?: return null
    val movedCard = card ?: return null
    val newFinish = finish?.let(Finish::fromApi) ?: return null
    val delta = quantityDelta ?: return null
    return CardMovement(
        id = id,
        occurredAt = at,
        kind = kind,
        card = HistoryCard(movedCard.id, movedCard.name, movedCard.setName, movedCard.number),
        finish = newFinish,
        previousFinish = previousFinish?.let(Finish::fromApi),
        quantityDelta = delta
    )
}
