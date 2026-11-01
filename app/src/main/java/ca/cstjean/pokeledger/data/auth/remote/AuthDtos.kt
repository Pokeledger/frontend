package ca.cstjean.pokeledger.data.auth.remote

import ca.cstjean.pokeledger.domain.auth.Secrets
import kotlinx.serialization.Serializable

// JSON shapes of the Auth service contract (docs/api/auth-register.md).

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
data class ApiErrorDto(
    val statusCode: Int,
    val code: String,
    val message: String = "",
    val errors: List<ApiFieldErrorDto> = emptyList()
)

@Serializable
data class ApiFieldErrorDto(val field: String, val code: String)
