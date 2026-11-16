package ca.cstjean.pokeledger.data.auth.remote

import ca.cstjean.pokeledger.domain.auth.Secrets
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/** Proposed additions to Auth: docs/api/password-recovery-contract.md. No session is created. */
interface PasswordRecoveryApi {
    @POST("auth/forgot-password")
    suspend fun requestCode(@Body body: RecoveryRequestDto): Response<Unit>

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body body: PasswordResetRequestDto): Response<Unit>
}

@Serializable
data class RecoveryRequestDto(val email: String)

@Serializable
data class PasswordResetRequestDto(val email: String, val code: String, val password: String) {
    override fun toString() =
        "PasswordResetRequestDto(email=$email, code=${Secrets.MASK}, password=${Secrets.MASK})"
}
