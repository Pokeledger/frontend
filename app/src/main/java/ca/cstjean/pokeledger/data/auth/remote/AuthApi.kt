package ca.cstjean.pokeledger.data.auth.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.HTTP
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

    /**
     * Deletes the account of [bearer] with all its sessions (P2A26E1-199): `204`, or `401 INVALID_CREDENTIALS`
     * for a wrong password (nothing deleted, the session stays), `401 UNAUTHORIZED` for a lost session.
     */
    @HTTP(method = "DELETE", path = "auth/account", hasBody = true)
    suspend fun deleteAccount(
        @Header("Authorization") bearer: String,
        @Body body: DeleteAccountRequestDto
    ): Response<Unit>
}
