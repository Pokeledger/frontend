package ca.cstjean.pokeledger.data.auth.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/** Auth service endpoints (docs/api/auth.md). Implemented by Retrofit, or by MockAuthApi. */
interface AuthApi {
    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequestDto): Response<AccountDto>

    @POST("auth/login")
    suspend fun login(@Body body: LoginRequestDto): Response<LoginResponseDto>

    // The two calls below name the session they act on ("Bearer <token>") instead of relying on the
    // current one: a renewal or a sign-out that finishes after another sign-in must not touch it.
    @POST("auth/refresh")
    suspend fun refresh(@Header("Authorization") bearer: String): Response<RefreshResponseDto>

    @POST("auth/logout")
    suspend fun logout(@Header("Authorization") bearer: String): Response<Unit>
}
