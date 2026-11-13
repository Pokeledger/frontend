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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** Maps N2 answers the same way for the real and the simulated server; nothing unreadable is guessed. */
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
        val outcome = caller.execute { api.confirm(preview.id, ConfirmImportDto(preview.revision)) }
        changes.changed()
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
    byRarity = byRarity.map { RarityStatistic(it.rarity, it.copies, it.distinctCards) },
    sets = sets.map {
        SetStatistic(it.setId, it.setName, it.base.toDomain(), it.secret?.toDomain())
    }
)
