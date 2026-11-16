package ca.cstjean.pokeledger.data.profile.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.Path

/**
 * Profiles on Core (N3.1–N3.2 of the plan, docs/api/profile-contract.md). Absent from Core main: simulated by
 * MockProfileApi while `pokeledger.mock.profile` is on. These annotations do not prove the route exists.
 */
interface ProfileApi {
    @GET("profiles/me")
    suspend fun me(): Response<OwnProfileDto>

    @PATCH("profiles/me")
    suspend fun updateMe(@Body body: UpdateProfileDto): Response<OwnProfileDto>

    @GET("profiles/{profileId}")
    suspend fun profile(@Path("profileId") profileId: String): Response<PublicProfileDto>
}
