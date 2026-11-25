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

/** Body of `POST /binders`: `color` null is the default colour, `complete` is left to Core. */
@Serializable
data class CoreBinderCreate(val name: String, val color: String?)

/** Body of `PUT /binders/{id}`: Core compares [expectedRevision] in the same transaction as the change. */
@Serializable
data class CoreBinderUpdate(val name: String, val color: String?, val expectedRevision: Int)

/** Body of `POST /binders/{id}/items`: Core's possession ids are numeric. */
@Serializable
data class CoreItemLink(val itemId: Int, val expectedRevision: Int)

@Serializable
data class CoreDeleted(val deleted: Boolean)

/**
 * Binder routes of Core v0.3.0, all with `X-PokeLedger-Binders-Version: 2`: string ids, colour, revision,
 * possessions and server sorts. The writes compare `expectedRevision` in their own transaction
 * (`409 REVISION_CONFLICT` without a change) and answer the detail of the binder in the personal order.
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
    suspend fun create(
        @Body body: CoreBinderCreate,
        @Header(VERSION_HEADER) version: String = VERSION
    ): Response<BinderDto>

    @PUT("binders/{id}")
    suspend fun update(
        @Path("id") id: String,
        @Body body: CoreBinderUpdate,
        @Header(VERSION_HEADER) version: String = VERSION
    ): Response<BinderDto>

    @DELETE("binders/{id}")
    suspend fun delete(@Path("id") id: String): Response<CoreDeleted>

    @POST("binders/{id}/items")
    suspend fun add(
        @Path("id") id: String,
        @Body body: CoreItemLink,
        @Header(VERSION_HEADER) version: String = VERSION
    ): Response<BinderDto>

    @DELETE("binders/{id}/items/{itemId}")
    suspend fun remove(
        @Path("id") id: String,
        @Path("itemId") itemId: Int,
        @Query("expectedRevision") expectedRevision: Int,
        @Header(VERSION_HEADER) version: String = VERSION
    ): Response<BinderDto>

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
 * Translates [BindersApi] to Core v0.3.0. Lists (every binder, `possessionIds` limited to `cardId`), details,
 * sorts, lineage coverage, colour, revision, one entry per card, the revision check of every write and the atomic
 * order are Core's. Only the numeric possession ids and the summaries built from Core's detail are translated here.
 */
class CoreV1BindersApi(private val remote: CoreBinderRoutes, private val server: MockServer) :
    BindersApi {
    override suspend fun listBinders(cardId: String?, name: String?): Response<BinderListDto> =
        scopedResponse { remote.list(cardId, name).requiredBody() }

    override suspend fun getBinder(id: String, sort: String): Response<BinderDto> =
        scopedResponse { remote.detail(id, sort).requiredBody().withoutUnreliablePrintedTotals() }

    override suspend fun createBinder(body: CreateBinderDto): Response<BinderSummaryDto> =
        scopedResponse {
            remote.create(CoreBinderCreate(body.name, body.color)).requiredBody().toSummary()
        }

    override suspend fun updateBinder(
        id: String,
        body: UpdateBinderDto
    ): Response<BinderSummaryDto> = scopedResponse {
        remote.update(id, CoreBinderUpdate(body.name, body.color, body.expectedRevision))
            .requiredBody()
            .toSummary()
    }

    override suspend fun deleteBinder(id: String): Response<DeletedBinderDto> = scopedResponse {
        check(remote.delete(id).requiredBody().deleted)
        DeletedBinderDto(id)
    }

    override suspend fun addItem(id: String, body: AddBinderItemDto): Response<BinderDto> =
        scopedResponse {
            val itemId = body.itemId.toIntOrNull() ?: refusal(HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
            val binder = remote.add(id, CoreItemLink(itemId, body.expectedRevision)).requiredBody()
            // Core answers the same possession linked again with the binder unchanged (same revision); the
            // contract refuses it (RM-BND-04). The answer itself says so: no extra read, no race window.
            if (binder.revision ==
                body.expectedRevision
            ) {
                refusal(HTTP_CONFLICT, "ALREADY_IN_BINDER")
            }
            binder.withoutUnreliablePrintedTotals()
        }

    override suspend fun removeItem(
        id: String,
        itemId: String,
        expectedRevision: Int
    ): Response<BinderDto> = scopedResponse {
        val possession = itemId.toIntOrNull() ?: refusal(HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
        remote.remove(
            id,
            possession,
            expectedRevision
        ).requiredBody().withoutUnreliablePrintedTotals()
    }

    override suspend fun reorder(id: String, body: BinderOrderRequestDto): Response<BinderDto> =
        scopedResponse { remote.order(id, body).requiredBody().withoutUnreliablePrintedTotals() }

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
}

private fun BinderDto.toSummary() =
    BinderSummaryDto(id, name, entries.size, emptyList(), color, revision)

private fun BinderDto.withoutUnreliablePrintedTotals(): BinderDto = copy(
    entries = entries.map { entry ->
        val card = entry.possession.card.withoutUnreliablePrintedTotal()
        entry.copy(possession = entry.possession.copy(card = card))
    }
)
