package ca.cstjean.pokeledger.domain.collection

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import java.time.Instant

// Import of a CSV and statistics of the collection (N2 of the plan, docs/api/collection-tools-contract.md).

enum class ImportRowStatus(val apiValue: String) {
    RECOGNIZED("recognized"),
    UNRECOGNIZED("unrecognized"),
    INVALID("invalid");

    companion object {
        fun fromApi(value: String?) = entries.firstOrNull { it.apiValue == value }
    }
}

/** One line of the file as the server read it; nothing is written before the confirmation. */
data class ImportRow(
    val line: Int,
    val card: CatalogCard?,
    val finish: Finish?,
    val quantity: Int?,
    val existingQuantity: Int?,
    val resultingQuantity: Int?,
    val status: ImportRowStatus,
    /** Why the line is refused (code of the server), null for a recognized line. */
    val reasonCode: String?
)

data class ImportPreviewSummary(
    val validRows: Int,
    val unrecognized: Int,
    val invalidRows: Int,
    val copiesToAdd: Long
)

data class ImportPreview(
    val id: String,
    val revision: Int,
    val expiresAt: Instant,
    val rows: List<ImportRow>,
    val summary: ImportPreviewSummary
)

/** What a confirmed import added (also the single history event of the import, A2.4). */
data class ImportSummary(
    val copiesAdded: Long,
    val cardsCreated: Int,
    val cardsUpdated: Int,
    val unrecognized: Int
)

sealed interface ImportPreviewResult {
    data class Success(val preview: ImportPreview) : ImportPreviewResult

    /** Over 1 MiB or 10 000 lines (checked on the phone first), or `413 IMPORT_TOO_LARGE`. */
    data object TooLarge : ImportPreviewResult

    /** `415 UNSUPPORTED_IMPORT_FORMAT`. */
    data object UnsupportedFormat : ImportPreviewResult

    /** `400 INVALID_IMPORT`: the structure of the file cannot be read (header, columns). */
    data object Invalid : ImportPreviewResult

    data class Failed(val failure: RequestFailure) : ImportPreviewResult
}

sealed interface ImportConfirmResult {
    data class Success(val summary: ImportSummary) : ImportConfirmResult

    /** `409 IMPORT_PREVIEW_STALE`: the inventory changed since the preview; a new preview is needed. */
    data object Stale : ImportConfirmResult

    /** `410 IMPORT_PREVIEW_EXPIRED`: too old; a new preview is needed. */
    data object Expired : ImportConfirmResult

    /**
     * `500 IMPORT_PARTIAL`: the import stopped in the middle and some lines may have been added. The preview must
     * not be confirmed again, nor the file imported again, before the inventory is checked: it would add them twice.
     */
    data object Partial : ImportConfirmResult

    data class Failed(val failure: RequestFailure) : ImportConfirmResult
}

data class RarityStatistic(val rarity: String?, val copies: Long, val distinctCards: Int)

/** Completion of one extension: [base] cards, the [secret] ones apart (null without secret cards). */
data class SetStatistic(
    val setId: String,
    val setName: String,
    val base: GoalProgress,
    val secret: GoalProgress?
)

/**
 * Counts of the whole filtered collection (N2.3), never of the pages shown: [copies], [distinctCards] (cards),
 * [references] (card and finish pairs), [duplicates] (copies beyond the first, per card and finish).
 */
data class CollectionStatistics(
    val copies: Long,
    val distinctCards: Int,
    val references: Int,
    val duplicates: Long,
    val byRarity: List<RarityStatistic>,
    val sets: List<SetStatistic>
)

sealed interface StatisticsResult {
    data class Success(val statistics: CollectionStatistics) : StatisticsResult

    data class Failed(val failure: RequestFailure) : StatisticsResult
}

interface CollectionToolsRepository {
    /** N2.1: sends the file for a preview; nothing is written. */
    suspend fun preview(fileName: String, content: ByteArray): ImportPreviewResult

    /** N2.2: applies the preview; replaying it gives the same result without adding again. */
    suspend fun confirm(preview: ImportPreview): ImportConfirmResult

    /** N2.3: null filters are not sent. */
    suspend fun statistics(setId: String?, rarity: String?, finish: Finish?): StatisticsResult
}

/** Limits chosen by the PO for the file, checked before it is sent. */
object ImportLimits {
    const val MAX_BYTES = 1024 * 1024
    const val MAX_LINES = 10_000
    const val FORMAT = "pokeledger_csv_v1"

    /** Lines of data (the header excluded) are counted; an empty last line is not a line. */
    fun isTooLarge(content: ByteArray): Boolean {
        if (content.size > MAX_BYTES) return true
        val lines = content.toString(Charsets.UTF_8).lineSequence().drop(1).count {
            it.isNotBlank()
        }
        return lines > MAX_LINES
    }
}
