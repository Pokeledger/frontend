package ca.cstjean.pokeledger.domain.history

import ca.cstjean.pokeledger.domain.catalog.Finish
import java.time.Instant

/** What a movement of the collection was (RM-HIS-01). The values are those of docs/api/history.md. */
enum class MovementKind(val apiValue: String) {
    ACQUISITION("acquisition"),
    REMOVAL("removal"),
    CORRECTION("correction");

    companion object {
        fun fromApi(value: String): MovementKind? = entries.firstOrNull { it.apiValue == value }
    }
}

/** The card an event is about, as the server names it. */
data class HistoryCard(val id: String, val name: String, val setName: String?, val number: String?)

/**
 * The balance of a confirmed import (RM-HIS-02): copies added, possessions created and raised, and the lines
 * the server did not recognize. There is never one line per card.
 */
data class ImportSummary(
    val copiesAdded: Long,
    val cardsCreated: Int,
    val cardsUpdated: Int,
    val unrecognized: Int
)

/** One line of the history. The server decides the order and the numbers; the app computes nothing. */
sealed interface HistoryEvent {
    val id: Int
    val occurredAt: Instant
}

/**
 * An acquisition, a removal or a correction of one possession. [quantityDelta] is signed. For a correction of
 * the finish, [finish] is the one obtained, [previousFinish] the one left and [quantityDelta] the quantity moved.
 * [scanned] is true only for an acquisition the server says confirmed a scan candidate.
 */
data class CardMovement(
    override val id: Int,
    override val occurredAt: Instant,
    val kind: MovementKind,
    val card: HistoryCard,
    val finish: Finish,
    val previousFinish: Finish?,
    val quantityDelta: Int,
    val scanned: Boolean = false
) : HistoryEvent

/** A confirmed import: a single event for the whole batch. */
data class ImportEvent(
    override val id: Int,
    override val occurredAt: Instant,
    val summary: ImportSummary
) : HistoryEvent

/** One page of the history, newest first. [nextCursor] is null on the last page; the app never reads it. */
data class HistoryPage(val events: List<HistoryEvent>, val nextCursor: String?)
