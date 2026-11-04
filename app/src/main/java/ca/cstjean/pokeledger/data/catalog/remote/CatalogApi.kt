package ca.cstjean.pokeledger.data.catalog.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/** Core catalog endpoints (docs/api/inventory.md). Implemented by Retrofit, or by MockCatalogApi. */
interface CatalogApi {
    @GET("catalog/cards")
    suspend fun searchCards(
        @Query("query") query: String,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Response<CatalogPageDto>

    @POST("catalog/verify")
    suspend fun verify(@Body body: VerifyRequestDto): Response<VerifyResponseDto>

    /** Candidates for what the scan read on a physical card; same page shape as the search. */
    @POST("catalog/match")
    suspend fun matchCards(
        @Body body: MatchRequestDto,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Response<CatalogPageDto>
}
