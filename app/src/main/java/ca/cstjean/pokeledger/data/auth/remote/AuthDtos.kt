package ca.cstjean.pokeledger.data.auth.remote

import ca.cstjean.pokeledger.domain.auth.Secrets
import kotlinx.serialization.Serializable

// JSON shapes of the Auth service contract (docs/api/auth.md).

@Serializable
data class RegisterRequestDto(val email: String, val username: String, val password: String) {
    override fun toString() =
        "RegisterRequestDto(email=$email, username=$username, password=${Secrets.MASK})"
}

@Serializable
data class AccountDto(
    val id: String,
    val email: String,
    val username: String,
    val createdAt: String
)

@Serializable
data class LoginRequestDto(val identifier: String, val password: String) {
    override fun toString() = "LoginRequestDto(identifier=$identifier, password=${Secrets.MASK})"
}

@Serializable
data class SessionUserDto(val id: String, val username: String, val role: String)

@Serializable
data class LoginResponseDto(val token: String, val expiresAt: String, val user: SessionUserDto) {
    override fun toString() =
        "LoginResponseDto(token=${Secrets.MASK}, expiresAt=$expiresAt, user=$user)"
}

@Serializable
data class RefreshResponseDto(val expiresAt: String)

@Serializable
data class ApiErrorDto(
    val statusCode: Int,
    val code: String,
    val message: String = "",
    val errors: List<ApiFieldErrorDto> = emptyList()
)

@Serializable
data class ApiFieldErrorDto(val field: String, val code: String)

/** Body of `DELETE /auth/account`: the current password confirms the deletion. */
@Serializable
data class DeleteAccountRequestDto(val password: String)
