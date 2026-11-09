package ca.cstjean.pokeledger.data.goals.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Core goals endpoints (goals-contract.md, proposed: Core has no route for them yet). Implemented by
 * Retrofit, or by MockGoalsApi. The extensions of a set goal come from the catalog (`GET /sets`).
 */
interface GoalsApi {
    @GET("goals")
    suspend fun listGoals(): Response<GoalListDto>

    @GET("goals/missing")
    suspend fun missingCards(): Response<MissingCardListDto>

    @GET("goals/{id}")
    suspend fun getGoal(@Path("id") id: String): Response<GoalDto>

    @POST("goals")
    suspend fun createGoal(@Body body: GoalCreateRequestDto): Response<GoalDto>

    @PATCH("goals/{id}")
    suspend fun updateGoal(
        @Path("id") id: String,
        @Body body: GoalUpdateRequestDto
    ): Response<GoalDto>

    @DELETE("goals/{id}")
    suspend fun deleteGoal(@Path("id") id: String): Response<DeletedGoalDto>
}
