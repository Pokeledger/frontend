package ca.cstjean.pokeledger.data.inventory.remote

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

/**
 * Core inventory endpoints (docs/api/inventory.md, proposed: Core has no route for them yet).
 * Implemented by Retrofit, or by MockInventoryApi. The filters of `GET /collection/items` reuse the
 * names of `GET /cards`; a null filter is not sent. `GET /collection/summary` takes the same filters.
 */
@Suppress("TooManyFunctions") // One function per route of the contract.
interface InventoryApi {
    @Streaming
    @GET("collection/export")
    suspend fun exportInventory(): Response<ResponseBody>

    @Suppress("LongParameterList") // One parameter per filter of the route.
    @GET("collection/items")
    suspend fun listItems(
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int,
        @Query("name") name: String? = null,
        @Query("setId") setId: String? = null,
        @Query("rarity") rarity: String? = null,
        @Query("finish") finish: String? = null,
        @Query("cardId") cardId: String? = null,
        @Query("nationalPokedexNumber") nationalPokedexNumber: Int? = null,
        @Query("quantity") quantity: Int? = null,
        @Query("minQuantity") minQuantity: Int? = null,
        @Query("sort") sort: String? = null
    ): Response<PossessionPageDto>

    @Suppress("LongParameterList") // The filters of `GET /collection/items`.
    @GET("collection/sets")
    suspend fun listSets(
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int,
        @Query("name") name: String? = null,
        @Query("rarity") rarity: String? = null,
        @Query("finish") finish: String? = null,
        @Query("nationalPokedexNumber") nationalPokedexNumber: Int? = null,
        @Query("quantity") quantity: Int? = null,
        @Query("minQuantity") minQuantity: Int? = null,
        @Query("sort") sort: String? = null
    ): Response<SetShelfPageDto>

    @Suppress("LongParameterList") // The filters of `GET /collection/items`.
    @GET("collection/summary")
    suspend fun summary(
        @Query("name") name: String? = null,
        @Query("setId") setId: String? = null,
        @Query("rarity") rarity: String? = null,
        @Query("finish") finish: String? = null,
        @Query("nationalPokedexNumber") nationalPokedexNumber: Int? = null,
        @Query("quantity") quantity: Int? = null,
        @Query("minQuantity") minQuantity: Int? = null
    ): Response<CollectionSummaryDto>

    @POST("collection/items")
    suspend fun addItem(@Body body: AddItemRequestDto): Response<PossessionDto>

    @POST("collection/local-cards")
    suspend fun createLocalCard(@Body body: LocalCardRequestDto): Response<CatalogCardDto>

    @PATCH("collection/items/{id}")
    suspend fun changeFinish(
        @Path("id") id: String,
        @Body body: ChangeFinishRequestDto
    ): Response<PossessionDto>

    @DELETE("collection/items/{id}")
    suspend fun removeItem(@Path("id") id: String): Response<RemovedItemDto>

    /**
     * Sends the photo of a copy (multipart, one `image` part; JPEG, PNG or WebP, 5 MiB at most), replacing
     * the previous one. Proposed: the backend route is P2A26E1-148.
     */
    @Multipart
    @PUT("collection/items/{id}/photo")
    suspend fun uploadPhoto(
        @Path("id") id: String,
        @Part image: MultipartBody.Part
    ): Response<PossessionDto>

    /** Removes the photo of a copy: the catalog picture is shown again (proposed, P2A26E1-148). */
    @DELETE("collection/items/{id}/photo")
    suspend fun removePhoto(@Path("id") id: String): Response<PossessionDto>

    /** Shows this copy in the inventory for its card; the other copies of the card stop (proposed). */
    @PUT("collection/items/{id}/cover")
    suspend fun setCover(@Path("id") id: String): Response<PossessionDto>
}
