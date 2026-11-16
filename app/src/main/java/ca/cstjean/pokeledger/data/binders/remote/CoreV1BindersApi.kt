package ca.cstjean.pokeledger.data.binders.remote

import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.common.coreV1Response
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.StoredBinderMeta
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

/**
 * Converts the released numeric ids/routes of main/v0.1.0 to the target contract of [BindersApi]. What main does
 * not do yet is simulated on this phone and said so in docs/integration/backend-integration.md: the colour and the
 * revision are kept in the mock state of the account (a conflict is only detected between changes made from this
 * phone), one entry per card is checked before adding, and the order is still saved link by link (a failure leaves
 * it partial).
 */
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
            val metas = metas()
            BinderListDto(
                remote.list(name).requiredBody().chunked(CONCURRENT_READS).flatMap { batch ->
                    coroutineScope {
                        batch.map { binder ->
                            async {
                                val links = remote.items(binder.id.toString()).requiredBody()
                                val meta = metas[binder.id.toString()] ?: StoredBinderMeta()
                                BinderSummaryDto(
                                    binder.id.toString(),
                                    binder.name,
                                    links.size,
                                    links.map { it.itemId.toString() }.filter {
                                        owned != null && it in owned
                                    },
                                    meta.color,
                                    meta.revision
                                )
                            }
                        }.awaitAll()
                    }
                }.sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
            )
        }

    override suspend fun getBinder(id: String, sort: String): Response<BinderDto> = scopedResponse {
        val binder = remote.get(id).requiredBody()
        val links = remote.items(id).requiredBody()
        val owned = if (links.isEmpty()) emptyMap() else possessions().associateBy { it.id }
        val entries = links.sortedBy { it.position }.mapNotNull { link ->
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
        val meta = metas()[id] ?: StoredBinderMeta()
        BinderDto(
            id,
            binder.name,
            sort,
            BinderSorting.sort(domain, parsed, lineage).map { byId.getValue(it.id) },
            LineageCoverageDto(coverage.known, coverage.total).takeIf {
                parsed == BinderSort.LINEAGE
            },
            meta.color,
            meta.revision
        )
    }

    // Core main requires `complete`: false is sent, at the PO's request (docs/integration/backend-integration.md).
    override suspend fun createBinder(body: CreateBinderDto): Response<BinderSummaryDto> =
        scopedResponse {
            val binder = remote.create(CoreV1BinderCreate(body.name, false)).requiredBody()
            val id = binder.id.toString()
            writeMeta(id) { StoredBinderMeta(color = body.color) }
            BinderSummaryDto(id, binder.name, 0, color = body.color)
        }

    override suspend fun updateBinder(
        id: String,
        body: UpdateBinderDto
    ): Response<BinderSummaryDto> = scopedResponse {
        checkRevision(id, body.expectedRevision)
        val binder = remote.rename(id, BinderNameRequestDto(body.name)).requiredBody()
        val meta = writeMeta(id) { it.copy(color = body.color, revision = it.revision + 1) }
        BinderSummaryDto(
            binder.id.toString(),
            binder.name,
            remote.items(id).requiredBody().size,
            color = meta.color,
            revision = meta.revision
        )
    }

    override suspend fun deleteBinder(id: String): Response<DeletedBinderDto> = scopedResponse {
        check(remote.delete(id).requiredBody().deleted)
        server.asUser { it.binderMeta.remove(id) }
        DeletedBinderDto(id)
    }

    override suspend fun addItem(id: String, body: AddBinderItemDto): Response<BinderEntryDto> =
        scopedResponse {
            checkRevision(id, body.expectedRevision)
            val links = remote.items(id).requiredBody()
            val owned = possessions().associateBy { it.id }
            val possession = owned[body.itemId] ?: refusal(HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
            // N1.3, not enforced by main: one entry per card, whatever the finish.
            if (links.any { owned[it.itemId.toString()]?.card?.id == possession.card.id }) {
                refusal(HTTP_CONFLICT, "CARD_ALREADY_IN_BINDER")
            }
            val link = remote.add(id, CoreV1ItemId(body.itemId.toInt())).requiredBody()
            bump(id)
            BinderEntryDto(link.id.toString(), possession, link.position + 1)
        }

    override suspend fun removeItem(
        id: String,
        itemId: String,
        expectedRevision: Int
    ): Response<RemovedEntryDto> = scopedResponse {
        checkRevision(id, expectedRevision)
        val link =
            remote.items(id).requiredBody().firstOrNull { it.itemId.toString() == itemId }
                ?: refusal(HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
        check(remote.remove(id, link.itemId).requiredBody().deleted)
        bump(id)
        RemovedEntryDto(link.id.toString())
    }

    override suspend fun reorder(id: String, body: BinderOrderRequestDto): Response<BinderDto> =
        scopedResponse {
            checkRevision(id, body.expectedRevision)
            val identity = server.currentIdentity()
            val links = remote.items(id).requiredBody().associateBy { it.id.toString() }
            if (body.entryIds.size != links.size || body.entryIds.toSet() != links.keys) {
                refusal(HTTP_BAD_REQUEST, "INVALID_ORDER")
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
                    if (link.position != position) {
                        remote.move(id, link.itemId, CoreV1Position(position)).requiredBody()
                    }
                }
                bump(id)
                getBinder(id, BinderSort.CUSTOM.apiValue).requiredBody()
            } catch (failure: HttpException) {
                if (failure.code() == HTTP_UNAUTHORIZED) throw failure
                bump(id)
                refusal(HTTP_CONFLICT, "PARTIAL_ORDER")
            } catch (_: IOException) {
                bump(id)
                refusal(HTTP_CONFLICT, "PARTIAL_ORDER")
            } catch (_: SerializationException) {
                bump(id)
                refusal(HTTP_CONFLICT, "PARTIAL_ORDER")
            }
        }

    private suspend fun metas(): Map<String, StoredBinderMeta> =
        server.asUser(persist = false) { it.binderMeta.toMap() }.orEmpty()

    private suspend fun checkRevision(id: String, expected: Int) {
        val current = metas()[id]?.revision ?: 0
        if (current != expected) refusal(HTTP_CONFLICT, "REVISION_CONFLICT")
    }

    private suspend fun bump(id: String) {
        writeMeta(id) { it.copy(revision = it.revision + 1) }
    }

    private suspend fun writeMeta(
        id: String,
        change: (StoredBinderMeta) -> StoredBinderMeta
    ): StoredBinderMeta = server.asUser { data ->
        change(data.binderMeta[id] ?: StoredBinderMeta()).also { data.binderMeta[id] = it }
    } ?: StoredBinderMeta()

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
        const val HTTP_BAD_REQUEST = 400
    }
}
