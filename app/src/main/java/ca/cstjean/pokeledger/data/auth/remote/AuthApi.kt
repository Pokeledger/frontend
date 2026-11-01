package ca.cstjean.pokeledger.data.auth.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/** Auth service endpoints (docs/api/auth-register.md). Implemented by Retrofit, or by MockAuthApi. */
interface AuthApi {
    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequestDto): Response<AccountDto>
}
