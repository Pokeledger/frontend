package ca.cstjean.pokeledger.data.inventory.remote

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Core inventory endpoints (docs/api/inventory.md). Implemented by Retrofit, or by MockInventoryApi. */
interface InventoryApi {
    @GET("collection/items")
    suspend fun listItems(
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Response<PossessionPageDto>

    @POST("collection/items")
    suspend fun addItem(@Body body: AddItemRequestDto): Response<PossessionDto>

    @POST("collection/local-cards")
    suspend fun createLocalCard(@Body body: LocalCardRequestDto): Response<CatalogCardDto>

    @PATCH("collection/items/{id}")
    suspend fun changeFinish(
        @Path("id") id: String,
        @Body body: ChangeFinishRequestDto
    ): Response<PossessionDto>
}
