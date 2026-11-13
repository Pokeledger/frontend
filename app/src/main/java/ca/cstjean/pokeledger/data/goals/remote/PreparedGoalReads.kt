package ca.cstjean.pokeledger.data.goals.remote

import retrofit2.Response

/** Internal adapter batch support; this is not a backend endpoint. */
interface PreparedGoalReads {
    suspend fun getPreparedGoal(id: String): Response<GoalDto>
}
