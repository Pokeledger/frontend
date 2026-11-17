package ca.cstjean.pokeledger.data.catalog.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Android catalog surface. main/v0.1.0 supplies /catalog/cards; CoreV1CatalogApi adapts
 * the remaining views while the missing endpoints stay simulated. See docs/integration/backend-integration.md.
 */
interface CatalogApi {
    @Suppress("LongParameterList") // One parameter per filter of the route.
    @GET("catalog/cards")
    suspend fun cards(
        @Query("name") name: String? = null,
        @Query("setId") setId: String? = null,
        @Query("rarity") rarity: String? = null,
        @Query("supertype") supertype: String? = null,
        @Query("number") number: String? = null,
        @Query("nationalPokedexNumber") nationalPokedexNumber: Int? = null,
        @Query("finish") finish: String? = null,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int,
        // O1.3: secret and type are on Core main; sort (relevance|name_asc) is proposed.
        @Query("secret") secret: Boolean? = null,
        @Query("type") type: String? = null,
        @Query("sort") sort: String? = null
    ): Response<CatalogPageDto>

    @GET("catalog/cards/{cardId}")
    suspend fun card(@Path("cardId") cardId: String): Response<CatalogCardDto>

    /** O1.1: every known extension, `name` contained without regard to case, `sort` release_date_desc|name_asc. */
    @GET("sets")
    suspend fun sets(
        @Query("name") name: String? = null,
        @Query("sort") sort: String? = null
    ): Response<CardSetListDto>

    /** The Pokémon the catalog has cards of, for the Pokémon filter (proposed). */
    @GET("pokemon")
    suspend fun pokemon(
        @Query("name") name: String? = null,
        @Query("nationalPokedexNumber") nationalPokedexNumber: Int? = null
    ): Response<PokemonListDto>

    /**
     * Candidates for what the scan read on a physical card; same page shape as the search. `collectorNumber`
     * is `number/total` with digits only, `pokedexNumber` 1 to 1500; an absent criterion is left out.
     */
    @GET("catalog/cards/match")
    suspend fun matchCards(
        @Query("name") name: String? = null,
        @Query("collectorNumber") collectorNumber: String? = null,
        @Query("pokedexNumber") pokedexNumber: Int? = null,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Response<CatalogPageDto>
}
