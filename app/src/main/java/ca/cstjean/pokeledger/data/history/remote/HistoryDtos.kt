package ca.cstjean.pokeledger.data.history.remote

import kotlinx.serialization.Serializable

// JSON shapes of the history contract (docs/api/history.md).

@Serializable
data class HistoryCardDto(
    val id: String,
    val name: String,
    val setName: String? = null,
    val number: String? = null
)

@Serializable
data class ImportSummaryDto(
    val copiesAdded: Long,
    val cardsCreated: Int,
    val cardsUpdated: Int,
    val unrecognized: Int
)

/**
 * One event; the fields that apply depend on [type] (`import` has a [summary], the others a [card]). [scanned] is
 * only sent on an acquisition (Core v0.3.0, P2A26E1-201): true when that addition confirmed a scan candidate.
 */
@Serializable
data class HistoryEventDto(
    val id: Int,
    val type: String,
    val occurredAt: String,
    val card: HistoryCardDto? = null,
    val finish: String? = null,
    val previousFinish: String? = null,
    val quantityDelta: Int? = null,
    val summary: ImportSummaryDto? = null,
    val scanned: Boolean? = null
)

@Serializable
data class HistoryPageDto(val items: List<HistoryEventDto>, val nextCursor: String? = null)
