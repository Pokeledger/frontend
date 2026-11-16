package ca.cstjean.pokeledger.data.collection.remote

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.goals.remote.GoalProgressDto
import ca.cstjean.pokeledger.data.history.remote.ImportSummaryDto
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Import and statistics of the collection on Core (N2 of the plan, docs/api/collection-tools-contract.md). None of
 * these routes is on Core main: MockCollectionToolsApi answers while `pokeledger.mock.import` is on.
 */
interface CollectionToolsApi {
    /** N2.1: multipart `file` (CSV) and `format=pokeledger_csv_v1`; `201 ImportPreview`, nothing written. */
    @Multipart
    @POST("collection/imports/preview")
    suspend fun preview(
        @Part file: MultipartBody.Part,
        @Part("format") format: RequestBody
    ): Response<ImportPreviewDto>

    /** N2.2: `200 ImportResult`; `409 IMPORT_PREVIEW_STALE`, `410 IMPORT_PREVIEW_EXPIRED`. */
    @POST("collection/imports/{importId}/confirm")
    suspend fun confirm(
        @Path("importId") importId: String,
        @Body body: ConfirmImportDto
    ): Response<ImportResultDto>

    /** N2.3: the whole filtered collection. */
    @GET("collection/statistics")
    suspend fun statistics(
        @Query("setId") setId: String? = null,
        @Query("rarity") rarity: String? = null,
        @Query("finish") finish: String? = null
    ): Response<CollectionStatisticsDto>
}

@Serializable
data class ImportRowDto(
    val line: Int,
    val card: CatalogCardDto? = null,
    val finish: String? = null,
    val quantity: Int? = null,
    val existingQuantity: Int? = null,
    val resultingQuantity: Int? = null,
    val status: String,
    val reasonCode: String? = null
)

@Serializable
data class ImportPreviewSummaryDto(
    val validRows: Int,
    val unrecognized: Int,
    val invalidRows: Int,
    val copiesToAdd: Long
)

@Serializable
data class ImportPreviewDto(
    val id: String,
    val revision: Int,
    val expiresAt: String,
    val rows: List<ImportRowDto>,
    val summary: ImportPreviewSummaryDto
)

@Serializable
data class ConfirmImportDto(val previewRevision: Int)

@Serializable
data class ImportResultDto(val id: String, val status: String, val summary: ImportSummaryDto)

@Serializable
data class RarityStatisticDto(val rarity: String? = null, val copies: Long, val distinctCards: Int)

@Serializable
data class SetStatisticDto(
    val setId: String,
    val setName: String,
    val base: GoalProgressDto,
    val secret: GoalProgressDto? = null
)

@Serializable
data class CollectionStatisticsDto(
    val copies: Long,
    val distinctCards: Int,
    val references: Int,
    val duplicates: Long,
    val byRarity: List<RarityStatisticDto> = emptyList(),
    val sets: List<SetStatisticDto> = emptyList()
)
