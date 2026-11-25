package ca.cstjean.pokeledger.data.history

import ca.cstjean.pokeledger.data.history.remote.HistoryCardDto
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
        null
    }
    return when {
        at == null -> null
        type == IMPORT_TYPE -> toImport(at)
        else -> toMovement(at)
    }
}

private fun HistoryEventDto.toImport(at: Instant): ImportEvent? = summary?.let {
    ImportEvent(
        id,
        at,
        ImportSummary(it.copiesAdded, it.cardsCreated, it.cardsUpdated, it.unrecognized)
    )
}

// Each missing or unknown field makes the whole event unshowable: the chain ends in null.
private fun HistoryEventDto.toMovement(at: Instant): CardMovement? =
    MovementKind.fromApi(type)?.let { kind -> card?.let { toMovement(at, kind, it) } }

private fun HistoryEventDto.toMovement(
    at: Instant,
    kind: MovementKind,
    movedCard: HistoryCardDto
): CardMovement? = finish?.let(Finish::fromApi)?.let { newFinish ->
    quantityDelta?.let { delta ->
        CardMovement(
            id = id,
            occurredAt = at,
            kind = kind,
            card = HistoryCard(movedCard.id, movedCard.name, movedCard.setName, movedCard.number),
            finish = newFinish,
            previousFinish = previousFinish?.let(Finish::fromApi),
            quantityDelta = delta,
            // Absent (old events, other types) is not scanned: nothing is guessed.
            scanned = kind == MovementKind.ACQUISITION && scanned == true
        )
    }
}
