package ca.cstjean.pokeledger.data.profile.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT

interface ProfileApi {
    @GET("auth/profile")
    suspend fun profile(): Response<ProfileDto>

    @PUT("auth/profile")
    suspend fun updateProfile(@Body body: UpdateProfileDto): Response<ProfileDto>
}
