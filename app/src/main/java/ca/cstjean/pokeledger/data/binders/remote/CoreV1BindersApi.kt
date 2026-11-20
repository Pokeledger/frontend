package ca.cstjean.pokeledger.data.binders.remote

import ca.cstjean.pokeledger.data.catalog.remote.withoutUnreliablePrintedTotal
import ca.cstjean.pokeledger.data.common.coreV1Response
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.requiredBody
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** A binder as Core writes it back after `POST`/`PUT /binders` (numeric id). */
@Serializable
data class CoreBinder(
    val id: Int,
    val name: String,
    val color: String? = null,
    val revision: Int = 0
)

/** Body of `POST`/`PUT /binders`: `color` null is the default colour, `complete` is left to Core. */
@Serializable
data class CoreBinderWrite(val name: String, val color: String?)

@Serializable
data class CoreItemLink(val itemId: Int)

@Serializable
data class CoreDeleted(val deleted: Boolean)

/**
 * Binder routes of Core v0.2.0-preview. The reads carry `X-PokeLedger-Binders-Version: 2` to get the Android
 * shapes (string ids, colour, revision, possessions, server sorts); the writes of the binder and of its entries
 * still answer the v0.1.0 shapes.
 */
interface CoreBinderRoutes {
    @GET("binders")
    suspend fun list(
        @Query("cardId") cardId: String?,
        @Query("name") name: String?,
        @Header(VERSION_HEADER) version: String = VERSION
    ): Response<BinderListDto>

    @GET("binders/{id}")
    suspend fun detail(
        @Path("id") id: String,
        @Query("sort") sort: String,
        @Header(VERSION_HEADER) version: String = VERSION
    ): Response<BinderDto>

    @POST("binders")
    suspend fun create(@Body body: CoreBinderWrite): Response<CoreBinder>

    @PUT("binders/{id}")
    suspend fun update(@Path("id") id: String, @Body body: CoreBinderWrite): Response<CoreBinder>

    @DELETE("binders/{id}")
    suspend fun delete(@Path("id") id: String): Response<CoreDeleted>

    @POST("binders/{id}/items")
    suspend fun add(@Path("id") id: String, @Body body: CoreItemLink): Response<Unit>

    @DELETE("binders/{id}/items/{itemId}")
    suspend fun remove(@Path("id") id: String, @Path("itemId") itemId: Int): Response<CoreDeleted>

    @PUT("binders/{id}/order")
    suspend fun order(
        @Path("id") id: String,
        @Body body: BinderOrderRequestDto
    ): Response<BinderDto>

    companion object {
        const val VERSION_HEADER = "X-PokeLedger-Binders-Version"
        const val VERSION = "2"
    }
}

/**
 * Translates [BindersApi] to Core v0.2.0-preview. Lists, details, sorts, lineage coverage, colour, revision, one
 * entry per card and the atomic order are Core's. Core does not check `expectedRevision` on the writes of a
 * binder or of its entries yet: the revision is compared with a fresh read just before the write, which narrows
 * the window of a lost update without closing it (docs/integration/backend-integration.md).
 */
@Suppress("TooManyFunctions") // One function per route of the contract, plus the revision check.
class CoreV1BindersApi(private val remote: CoreBinderRoutes, private val server: MockServer) :
    BindersApi {
    override suspend fun listBinders(cardId: String?, name: String?): Response<BinderListDto> =
        scopedResponse {
            val all = remote.list(null, name).requiredBody()
            if (cardId == null) return@scopedResponse all
            // With `cardId`, Core lists only the binders that already hold the card; the contract lists them
            // all, with `possessionIds` limited to that card.
            val holding = remote.list(cardId, name).requiredBody().items
                .associate { it.id to it.possessionIds }
            BinderListDto(
                all.items.map { it.copy(possessionIds = holding[it.id].orEmpty()) }
            )
        }

    override suspend fun getBinder(id: String, sort: String): Response<BinderDto> =
        scopedResponse { detail(id, sort) }

    override suspend fun createBinder(body: CreateBinderDto): Response<BinderSummaryDto> =
        scopedResponse {
            val binder = remote.create(CoreBinderWrite(body.name, body.color)).requiredBody()
            BinderSummaryDto(
                binder.id.toString(),
                binder.name,
                0,
                emptyList(),
                binder.color,
                binder.revision
            )
        }

    override suspend fun updateBinder(
        id: String,
        body: UpdateBinderDto
    ): Response<BinderSummaryDto> = scopedResponse {
        val current = checkRevision(id, body.expectedRevision)
        val binder = remote.update(id, CoreBinderWrite(body.name, body.color)).requiredBody()
        BinderSummaryDto(
            binder.id.toString(),
            binder.name,
            current.entries.size,
            emptyList(),
            binder.color,
            binder.revision
        )
    }

    override suspend fun deleteBinder(id: String): Response<DeletedBinderDto> = scopedResponse {
        check(remote.delete(id).requiredBody().deleted)
        DeletedBinderDto(id)
    }

    override suspend fun addItem(id: String, body: AddBinderItemDto): Response<BinderEntryDto> =
        scopedResponse {
            val current = checkRevision(id, body.expectedRevision)
            // Core accepts the same possession twice without a change; the contract refuses it.
            if (current.entries.any { it.possession.id == body.itemId }) {
                refusal(HTTP_CONFLICT, "ALREADY_IN_BINDER")
            }
            val itemId = body.itemId.toIntOrNull() ?: refusal(HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
            remote.add(id, CoreItemLink(itemId)).requiredBody()
            // Core answers the v0.1.0 link: the entry with its possession is read back in the personal order.
            detail(id, CUSTOM).entries.firstOrNull { it.possession.id == body.itemId }
                ?: refusal(HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
        }

    override suspend fun removeItem(
        id: String,
        itemId: String,
        expectedRevision: Int
    ): Response<RemovedEntryDto> = scopedResponse {
        val current = checkRevision(id, expectedRevision)
        val entry = current.entries.firstOrNull { it.possession.id == itemId }
            ?: refusal(HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
        val possession = itemId.toIntOrNull() ?: refusal(HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
        check(remote.remove(id, possession).requiredBody().deleted)
        RemovedEntryDto(entry.id)
    }

    override suspend fun reorder(id: String, body: BinderOrderRequestDto): Response<BinderDto> =
        scopedResponse { remote.order(id, body).requiredBody().withoutUnreliablePrintedTotals() }

    private suspend fun detail(id: String, sort: String): BinderDto =
        remote.detail(id, sort).requiredBody().withoutUnreliablePrintedTotals()

    private suspend fun checkRevision(id: String, expected: Int): BinderDto {
        val current = detail(id, CUSTOM)
        if (current.revision != expected) refusal(HTTP_CONFLICT, "REVISION_CONFLICT")
        return current
    }

    private suspend fun <T> scopedResponse(block: suspend () -> T): Response<T> {
        val identity = server.currentIdentity()
        return coreV1Response {
            val result = block()
            if (server.currentIdentity() != identity) throw CancellationException("Session changed")
            result
        }
    }

    private fun refusal(status: Int, code: String): Nothing = throw HttpException(
        Response.error<Nothing>(
            status,
            "{\"statusCode\":$status,\"code\":\"$code\"}".toResponseBody(
                "application/json".toMediaType()
            )
        )
    )

    private companion object {
        const val CUSTOM = "custom"
    }
}

private fun BinderDto.withoutUnreliablePrintedTotals(): BinderDto = copy(
    entries = entries.map { entry ->
        val card = entry.possession.card.withoutUnreliablePrintedTotal()
        entry.copy(possession = entry.possession.copy(card = card))
    }
)
