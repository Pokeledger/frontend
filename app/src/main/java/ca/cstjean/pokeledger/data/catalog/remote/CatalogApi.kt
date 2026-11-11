package ca.cstjean.pokeledger.data.catalog.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Core catalog endpoints (docs/api/inventory.md). Implemented by Retrofit, or by MockCatalogApi.
 * `GET /cards` keeps the path and the filter names of the route Core already has (`name`, `setId`,
 * `rarity`, `supertype`); `number`, `nationalPokedexNumber`, `finish`, `page` and `pageSize` are
 * proposed. A null parameter is not sent.
 */
interface CatalogApi {
    @Suppress("LongParameterList") // One parameter per filter of the route.
    @GET("cards")
    suspend fun cards(
        @Query("name") name: String? = null,
        @Query("setId") setId: String? = null,
        @Query("rarity") rarity: String? = null,
        @Query("supertype") supertype: String? = null,
        @Query("number") number: String? = null,
        @Query("nationalPokedexNumber") nationalPokedexNumber: Int? = null,
        @Query("finish") finish: String? = null,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Response<CatalogPageDto>

    @GET("cards/{cardId}")
    suspend fun card(@Path("cardId") cardId: String): Response<CatalogCardDto>

    @GET("sets")
    suspend fun sets(): Response<CardSetListDto>

    /** The Pokémon the catalog has cards of, for the Pokémon filter (proposed). */
    @GET("pokemon")
    suspend fun pokemon(): Response<PokemonListDto>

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
