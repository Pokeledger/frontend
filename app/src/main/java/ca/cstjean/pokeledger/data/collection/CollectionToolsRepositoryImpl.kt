package ca.cstjean.pokeledger.data.collection

import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.collection.remote.CollectionStatisticsDto
import ca.cstjean.pokeledger.data.collection.remote.CollectionToolsApi
import ca.cstjean.pokeledger.data.collection.remote.ConfirmImportDto
import ca.cstjean.pokeledger.data.collection.remote.ImportPreviewDto
import ca.cstjean.pokeledger.data.collection.remote.ImportRowDto
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.data.goals.remote.GoalProgressDto
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.knownRarity
import ca.cstjean.pokeledger.domain.collection.CollectionStatistics
import ca.cstjean.pokeledger.domain.collection.CollectionToolsRepository
import ca.cstjean.pokeledger.domain.collection.ImportConfirmResult
import ca.cstjean.pokeledger.domain.collection.ImportLimits
import ca.cstjean.pokeledger.domain.collection.ImportPreview
import ca.cstjean.pokeledger.domain.collection.ImportPreviewResult
import ca.cstjean.pokeledger.domain.collection.ImportPreviewSummary
import ca.cstjean.pokeledger.domain.collection.ImportRow
import ca.cstjean.pokeledger.domain.collection.ImportRowStatus
import ca.cstjean.pokeledger.domain.collection.ImportSummary
import ca.cstjean.pokeledger.domain.collection.RarityStatistic
import ca.cstjean.pokeledger.domain.collection.SetStatistic
import ca.cstjean.pokeledger.domain.collection.StatisticsResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import java.time.Instant
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** Maps import and statistics answers; nothing unreadable is guessed. */
class CollectionToolsRepositoryImpl @Inject constructor(
    private val api: CollectionToolsApi,
    private val caller: ApiCaller,
    private val changes: InventoryChanges
) : CollectionToolsRepository {
    override suspend fun preview(fileName: String, content: ByteArray): ImportPreviewResult {
        if (ImportLimits.isTooLarge(content)) return ImportPreviewResult.TooLarge
        val file = MultipartBody.Part.createFormData(
            "file",
            fileName,
            content.toRequestBody(CSV)
        )
        val format = ImportLimits.FORMAT.toRequestBody(TEXT)
        return when (val outcome = caller.execute { api.preview(file, format) }) {
            is ApiOutcome.Success -> outcome.body.toDomain()
                ?.let { ImportPreviewResult.Success(it) }
                ?: ImportPreviewResult.Failed(RequestFailure.SERVER)

            is ApiOutcome.Rejected -> when (outcome.error.code) {
                "IMPORT_TOO_LARGE" -> ImportPreviewResult.TooLarge
                "UNSUPPORTED_IMPORT_FORMAT" -> ImportPreviewResult.UnsupportedFormat
                "INVALID_IMPORT" -> ImportPreviewResult.Invalid
                else -> ImportPreviewResult.Failed(RequestFailure.SERVER)
            }

            is ApiOutcome.Failed -> ImportPreviewResult.Failed(outcome.failure)
        }
    }

    // A lost answer may have been applied: the inventory is read again either way (InventoryChanges).
    override suspend fun confirm(preview: ImportPreview): ImportConfirmResult {
        var partial = false
        val outcome = caller.execute {
            api.confirm(preview.id, ConfirmImportDto(preview.revision)).also {
                partial = it.isPartialImport()
            }
        }
        changes.changed()
        if (partial) return ImportConfirmResult.Partial
        return when (outcome) {
            is ApiOutcome.Success -> outcome.body.summary.let {
                ImportConfirmResult.Success(
                    ImportSummary(it.copiesAdded, it.cardsCreated, it.cardsUpdated, it.unrecognized)
                )
            }

            is ApiOutcome.Rejected -> when (outcome.error.code) {
                "IMPORT_PREVIEW_STALE" -> ImportConfirmResult.Stale
                "IMPORT_PREVIEW_EXPIRED" -> ImportConfirmResult.Expired
                else -> ImportConfirmResult.Failed(RequestFailure.SERVER)
            }

            is ApiOutcome.Failed -> ImportConfirmResult.Failed(outcome.failure)
        }
    }

    /**
     * `500 IMPORT_PARTIAL`: a 500 is a server error for [ApiCaller], which never reads its body; this one says
     * that some lines may be in the inventory already, so its code is read here.
     */
    private fun retrofit2.Response<*>.isPartialImport(): Boolean =
        code() == HTTP_INTERNAL_ERROR && runCatching {
            Json.parseToJsonElement(errorBody()?.string().orEmpty())
                .jsonObject["code"]?.jsonPrimitive?.content == CODE_IMPORT_PARTIAL
        }.getOrDefault(false)

    override suspend fun statistics(
        setId: String?,
        rarity: String?,
        finish: Finish?
    ): StatisticsResult =
        when (val outcome = caller.execute { api.statistics(setId, rarity, finish?.apiValue) }) {
            is ApiOutcome.Success -> StatisticsResult.Success(outcome.body.toDomain())
            is ApiOutcome.Rejected -> StatisticsResult.Failed(RequestFailure.SERVER)
            is ApiOutcome.Failed -> StatisticsResult.Failed(outcome.failure)
        }

    private companion object {
        val CSV = "text/csv".toMediaType()
        val TEXT = "text/plain".toMediaType()
        const val HTTP_INTERNAL_ERROR = 500
        const val CODE_IMPORT_PARTIAL = "IMPORT_PARTIAL"
    }
}

private fun ImportPreviewDto.toDomain(): ImportPreview? {
    val expires = try {
        Instant.parse(expiresAt)
    } catch (_: DateTimeParseException) {
        null
    }
    val lines = rows.map { it.toDomain() }
    return if (expires == null || lines.any { it == null }) {
        null
    } else {
        ImportPreview(
            id = id,
            revision = revision,
            expiresAt = expires,
            rows = lines.filterNotNull(),
            summary = ImportPreviewSummary(
                summary.validRows,
                summary.unrecognized,
                summary.invalidRows,
                summary.copiesToAdd
            )
        )
    }
}

private fun ImportRowDto.toDomain(): ImportRow? = ImportRowStatus.fromApi(status)?.let {
    ImportRow(
        line = line,
        card = card?.toDomain(),
        finish = finish?.let(Finish::fromApi),
        quantity = quantity,
        existingQuantity = existingQuantity,
        resultingQuantity = resultingQuantity,
        status = it,
        reasonCode = reasonCode
    )
}

private fun GoalProgressDto.toDomain() = GoalProgress(
    completed = completed,
    total = total,
    acquired = acquired,
    target = target,
    missing = missing ?: (target - acquired).coerceAtLeast(0)
)

private fun CollectionStatisticsDto.toDomain() = CollectionStatistics(
    copies = copies,
    distinctCards = distinctCards,
    references = references,
    duplicates = duplicates,
    // The provider's « None » is no rarity: counted with the unknown ones, on one line.
    byRarity = byRarity.groupBy { knownRarity(it.rarity) }.map { (rarity, lines) ->
        RarityStatistic(rarity, lines.sumOf { it.copies }, lines.sumOf { it.distinctCards })
    },
    sets = sets.map {
        SetStatistic(it.setId, it.setName, it.base.toDomain(), it.secret?.toDomain())
    }
)
