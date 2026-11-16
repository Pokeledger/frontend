package ca.cstjean.pokeledger.data.binders.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Android binder surface (O3 and N1 of the plan, docs/api/binders-contract.md), also implemented by the mock.
 * CoreV1BindersApi translates it to the released routes and numeric ids of main/v0.1.0, and simulates on this
 * phone what main does not keep yet (colour, revision, one entry per card). The annotations describe the target
 * contract, not main's wire routes.
 */
interface BindersApi {
    /** O3.1: by name then id; `possessionIds` only lists those of [cardId] when it is given. */
    @GET("binders")
    suspend fun listBinders(
        @Query("cardId") cardId: String? = null,
        @Query("name") name: String? = null
    ): Response<BinderListDto>

    /** O3.2: possessions included; `coverage` for the lineage sort only. */
    @GET("binders/{binderId}")
    suspend fun getBinder(
        @Path("binderId") id: String,
        @Query("sort") sort: String
    ): Response<BinderDto>

    /** N1.1: `201 BinderSummary`. */
    @POST("binders")
    suspend fun createBinder(@Body body: CreateBinderDto): Response<BinderSummaryDto>

    /** N1.2: name and colour with the revision read; `409 REVISION_CONFLICT`. */
    @PUT("binders/{binderId}")
    suspend fun updateBinder(
        @Path("binderId") id: String,
        @Body body: UpdateBinderDto
    ): Response<BinderSummaryDto>

    /** N1.5: the associations go, never the possessions. */
    @DELETE("binders/{binderId}")
    suspend fun deleteBinder(@Path("binderId") id: String): Response<DeletedBinderDto>

    /** N1.3: one entry per card; `409 CARD_ALREADY_IN_BINDER` even in another finish. */
    @POST("binders/{binderId}/items")
    suspend fun addItem(
        @Path("binderId") id: String,
        @Body body: AddBinderItemDto
    ): Response<BinderEntryDto>

    /** N1.4: by possession id (never the entry id); answers the id of the entry removed. */
    @DELETE("binders/{binderId}/items/{itemId}")
    suspend fun removeItem(
        @Path("binderId") id: String,
        @Path("itemId") itemId: String,
        @Query("expectedRevision") expectedRevision: Int
    ): Response<RemovedEntryDto>

    /** O3.3: the whole personal order at once; `400 INVALID_ORDER`, `409 REVISION_CONFLICT`. */
    @PUT("binders/{binderId}/order")
    suspend fun reorder(
        @Path("binderId") id: String,
        @Body body: BinderOrderRequestDto
    ): Response<BinderDto>
}
