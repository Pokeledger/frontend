package ca.cstjean.pokeledger.domain.collection

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import java.time.Instant

// Import of a CSV and statistics of the collection (docs/api/collection-tools-contract.md).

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

/** What a confirmed import added (also the single history event of the import). */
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
 * Counts of the whole filtered collection, never of the pages shown: [copies], [distinctCards] (cards),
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
    /** Sends the file for a preview; nothing is written. */
    suspend fun preview(fileName: String, content: ByteArray): ImportPreviewResult

    /** Applies the preview; replaying it gives the same result without adding again. */
    suspend fun confirm(preview: ImportPreview): ImportConfirmResult

    /** Null filters are not sent. */
    suspend fun statistics(setId: String?, rarity: String?, finish: Finish?): StatisticsResult
}

/**
 * Limits of Core for the file (v0.3.3, P2A26E1-215: an export of 100 000 cards is imported again), checked
 * before it is sent. Beyond either one, Core answers `413 IMPORT_TOO_LARGE`.
 */
object ImportLimits {
    const val MAX_BYTES = 32 * 1024 * 1024
    const val MAX_LINES = 100_000
    const val FORMAT = "pokeledger_csv_v1"

    /**
     * Lines of data (the header excluded) are counted; a blank line is not a line. The bytes are scanned as
     * they are: a 32 MiB file is never copied into a String.
     */
    fun isTooLarge(content: ByteArray): Boolean =
        content.size > MAX_BYTES || dataLines(content) > MAX_LINES

    /** Non-blank lines after the first one; `\n`, `\r\n` and `\r` all end a line, as in [lineSequence]. */
    internal fun dataLines(content: ByteArray): Int {
        var lines = 0
        var header = true
        var blank = true
        var index = 0
        while (index < content.size) {
            val byte = content[index]
            if (byte == LF || byte == CR) {
                if (header) {
                    header = false
                } else if (!blank) {
                    lines++
                }
                blank = true
                if (byte == CR && index + 1 < content.size && content[index + 1] == LF) index++
            } else if (blank && !byte.isAsciiBlank()) {
                blank = false
            }
            index++
        }
        if (!header && !blank) lines++
        return lines
    }

    // Bytes of a multi-byte UTF-8 character are negative, so never blank: a line made only of Unicode
    // spaces (no-break space, for example) counts as data, unlike isBlank(). A CSV never has one.
    private fun Byte.isAsciiBlank() = this == SPACE || this == TAB || this == VT || this == FF

    private const val LF: Byte = 0x0A
    private const val CR: Byte = 0x0D
    private const val SPACE: Byte = 0x20
    private const val TAB: Byte = 0x09
    private const val VT: Byte = 0x0B
    private const val FF: Byte = 0x0C
}
