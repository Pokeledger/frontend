package ca.cstjean.pokeledger.data.history.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Core history endpoint (docs/api/history.md, proposed: Core has no route for it yet). Implemented by
 * Retrofit, or by MockHistoryApi. Read only: there is no route to restore, change or delete an event.
 */
interface HistoryApi {
    @GET("history/events")
    suspend fun events(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null,
        @Query("type") type: String? = null,
        @Query("order") order: String? = null
    ): Response<HistoryPageDto>
}
