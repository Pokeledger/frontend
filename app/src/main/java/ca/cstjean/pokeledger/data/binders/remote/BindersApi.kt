package ca.cstjean.pokeledger.data.binders.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Android binder surface, also implemented by the mock. CoreV1BindersApi translates the
 * released routes and numeric ids of CoreV1BinderRoutes to these screen-facing DTOs.
 * The annotations below describe the proposed Android contract, not main/v0.1.0's wire routes.
 */
interface BindersApi {
    @GET("binders")
    suspend fun listBinders(
        @Query("cardId") cardId: String? = null,
        @Query("name") name: String? = null
    ): Response<BinderListDto>

    @GET("binders/{id}")
    suspend fun getBinder(@Path("id") id: String, @Query("sort") sort: String): Response<BinderDto>

    @POST("binders")
    suspend fun createBinder(@Body body: BinderNameRequestDto): Response<BinderSummaryDto>

    @PATCH("binders/{id}")
    suspend fun renameBinder(
        @Path("id") id: String,
        @Body body: BinderNameRequestDto
    ): Response<BinderSummaryDto>

    @DELETE("binders/{id}")
    suspend fun deleteBinder(@Path("id") id: String): Response<DeletedBinderDto>

    @POST("binders/{id}/cards")
    suspend fun addCard(
        @Path("id") id: String,
        @Body body: AddToBinderRequestDto
    ): Response<BinderEntryDto>

    @DELETE("binders/{id}/cards/{entryId}")
    suspend fun removeCard(
        @Path("id") id: String,
        @Path("entryId") entryId: String
    ): Response<RemovedEntryDto>

    @PUT("binders/{id}/order")
    suspend fun reorder(
        @Path("id") id: String,
        @Body body: BinderOrderRequestDto
    ): Response<BinderDto>
}
