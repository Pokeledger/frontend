package ca.cstjean.pokeledger.data.binders.remote

import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.common.coreV1Response
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.readCorePagesConcurrent
import ca.cstjean.pokeledger.data.common.requiredBody
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import ca.cstjean.pokeledger.data.inventory.toDomain
import ca.cstjean.pokeledger.domain.binders.BinderEntry
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.binders.BinderSorting
import ca.cstjean.pokeledger.domain.binders.LineageIndex
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class CoreV1Binder(val id: Int, val name: String)

@Serializable
data class CoreV1BinderCreate(val name: String, val complete: Boolean)

@Serializable
data class CoreV1Link(val id: Int, val itemId: Int, val position: Int)

@Serializable
data class CoreV1ItemId(val itemId: Int)

@Serializable
data class CoreV1Position(val position: Int)

@Serializable
data class CoreV1Deleted(val deleted: Boolean)

interface CoreV1BinderRoutes {
    @GET("binders")
    suspend fun list(@Query("name") name: String?): Response<List<CoreV1Binder>>

    @GET("binders/{id}")
    suspend fun get(@Path("id") id: String): Response<CoreV1Binder>

    @POST("binders")
    suspend fun create(@Body body: CoreV1BinderCreate): Response<CoreV1Binder>

    @PUT("binders/{id}")
    suspend fun rename(
        @Path("id") id: String,
        @Body body: BinderNameRequestDto
    ): Response<CoreV1Binder>

    @DELETE("binders/{id}")
    suspend fun delete(@Path("id") id: String): Response<CoreV1Deleted>

    @GET("binders/{id}/items")
    suspend fun items(@Path("id") id: String): Response<List<CoreV1Link>>

    @POST("binders/{id}/items")
    suspend fun add(@Path("id") id: String, @Body body: CoreV1ItemId): Response<CoreV1Link>

    @PUT("binders/{id}/items/{itemId}")
    suspend fun move(
        @Path("id") id: String,
        @Path("itemId") itemId: Int,
        @Body body: CoreV1Position
    ): Response<CoreV1Link>

    @DELETE("binders/{id}/items/{itemId}")
    suspend fun remove(@Path("id") id: String, @Path("itemId") itemId: Int): Response<CoreV1Deleted>
}

/** Converts the released numeric ids/routes to the existing screens' contract. */
@Suppress("TooManyFunctions")
class CoreV1BindersApi(
    private val remote: CoreV1BinderRoutes,
    private val inventory: InventoryApi,
    private val catalog: CoreV1CatalogApi,
    private val server: MockServer
) : BindersApi {
    override suspend fun listBinders(cardId: String?, name: String?): Response<BinderListDto> =
        scopedResponse {
            val owned = cardId?.let { possessions(it).map { item -> item.id }.toSet() }
            BinderListDto(
                remote.list(name).requiredBody().chunked(CONCURRENT_READS).flatMap { batch ->
                    coroutineScope {
                        batch.map { binder ->
                            async {
                                val links = remote.items(binder.id.toString()).requiredBody()
                                BinderSummaryDto(
                                    binder.id.toString(),
                                    binder.name,
                                    links.size,
                                    links.map { it.itemId.toString() }.filter {
                                        owned != null &&
                                            it in owned
                                    }
                                )
                            }
                        }.awaitAll()
                    }
                }.sortedBy { it.name.lowercase() }
            )
        }

    override suspend fun getBinder(id: String, sort: String): Response<BinderDto> = scopedResponse {
        val binder = remote.get(id).requiredBody()
        val links = remote.items(id).requiredBody()
        val owned = if (links.isEmpty()) emptyMap() else possessions().associateBy { it.id }
        val entries = links.mapNotNull { link ->
            owned[link.itemId.toString()]?.let {
                BinderEntryDto(
                    link.id.toString(),
                    it,
                    link.position + 1
                )
            }
        }
        val parsed = requireNotNull(BinderSort.fromApi(sort))
        val domain = entries.mapNotNull { entry ->
            entry.possession.toDomain()?.let { BinderEntry(entry.id, it, entry.position) }
        }
        val lineage = LineageIndex(
            if (parsed == BinderSort.LINEAGE && domain.isNotEmpty()) {
                catalog.allCards().map { it.toDomain() }
            } else {
                domain.map { it.possession.card }
            }
        )
        val byId = entries.associateBy { it.id }
        val coverage = BinderSorting.coverage(domain, lineage)
        BinderDto(
            id,
            binder.name,
            sort,
            BinderSorting.sort(domain, parsed, lineage).map {
                byId.getValue(it.id)
            },
            LineageCoverageDto(coverage.known, coverage.total).takeIf {
                parsed == BinderSort.LINEAGE
            }
        )
    }

    override suspend fun createBinder(body: BinderNameRequestDto): Response<BinderSummaryDto> =
        scopedResponse {
            val binder = remote.create(CoreV1BinderCreate(body.name, false)).requiredBody()
            BinderSummaryDto(binder.id.toString(), binder.name, 0)
        }

    override suspend fun renameBinder(
        id: String,
        body: BinderNameRequestDto
    ): Response<BinderSummaryDto> = scopedResponse {
        val binder = remote.rename(id, body).requiredBody()
        BinderSummaryDto(binder.id.toString(), binder.name, remote.items(id).requiredBody().size)
    }

    override suspend fun deleteBinder(id: String): Response<DeletedBinderDto> = scopedResponse {
        check(remote.delete(id).requiredBody().deleted)
        DeletedBinderDto(id)
    }

    override suspend fun addCard(
        id: String,
        body: AddToBinderRequestDto
    ): Response<BinderEntryDto> = scopedResponse {
        val links = remote.items(id).requiredBody()
        if (links.any {
                it.itemId.toString() == body.possessionId
            }
        ) {
            refusal(HTTP_CONFLICT, "ALREADY_IN_BINDER")
        }
        val possession = possessions().firstOrNull { it.id == body.possessionId }
            ?: refusal(HTTP_NOT_FOUND, "POSSESSION_NOT_FOUND")
        val link = remote.add(id, CoreV1ItemId(body.possessionId.toInt())).requiredBody()
        BinderEntryDto(link.id.toString(), possession, link.position + 1)
    }

    override suspend fun removeCard(id: String, entryId: String): Response<RemovedEntryDto> =
        scopedResponse {
            val link = remote.items(id).requiredBody().firstOrNull { it.id.toString() == entryId }
                ?: refusal(HTTP_NOT_FOUND, "ENTRY_NOT_FOUND")
            check(remote.remove(id, link.itemId).requiredBody().deleted)
            RemovedEntryDto(entryId)
        }

    override suspend fun reorder(id: String, body: BinderOrderRequestDto): Response<BinderDto> =
        scopedResponse {
            val identity = server.currentIdentity()
            val links = remote.items(id).requiredBody().associateBy { it.id.toString() }
            if (body.entryIds.size != links.size ||
                body.entryIds.toSet() != links.keys
            ) {
                refusal(HTTP_CONFLICT, "ORDER_MISMATCH")
            }
            // v0.1.0 stores individual zero-based positions. A failure may leave a partial order.
            try {
                body.entryIds.forEachIndexed { position, entry ->
                    if (server.currentIdentity() !=
                        identity
                    ) {
                        throw CancellationException("Session changed")
                    }
                    val link = links.getValue(entry)
                    if (link.position !=
                        position
                    ) {
                        remote.move(id, link.itemId, CoreV1Position(position)).requiredBody()
                    }
                }
                getBinder(id, BinderSort.CUSTOM.apiValue).requiredBody()
            } catch (failure: HttpException) {
                if (failure.code() == HTTP_UNAUTHORIZED) throw failure
                refusal(HTTP_CONFLICT, "PARTIAL_ORDER")
            } catch (_: IOException) {
                refusal(HTTP_CONFLICT, "PARTIAL_ORDER")
            } catch (_: SerializationException) {
                refusal(HTTP_CONFLICT, "PARTIAL_ORDER")
            }
        }

    private suspend fun possessions(cardId: String? = null): List<PossessionDto> {
        val identity = server.currentIdentity()
        return readCorePagesConcurrent({
            server.currentIdentity() == identity
        }, { it.id }) { page ->
            val result = inventory.listItems(page, PAGE_SIZE, cardId = cardId).requiredBody()
            result.items to result.total
        }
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
        const val CONCURRENT_READS = 4
        const val PAGE_SIZE = 100
    }
}
