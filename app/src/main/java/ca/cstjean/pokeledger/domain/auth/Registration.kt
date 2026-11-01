package ca.cstjean.pokeledger.domain.auth

/** What the user typed in the sign-up form. Only [email] and [username] may outlive the screen. */
data class RegistrationForm(
    val email: String,
    val username: String,
    val password: String,
    val passwordConfirmation: String
)

/** Account returned by the Auth service; it never contains a secret. */
data class Account(val id: String, val email: String, val username: String)

enum class RegistrationField { EMAIL, USERNAME, PASSWORD, PASSWORD_CONFIRMATION }

/** Reasons a field is refused, shared by the local validation and the Auth service (docs/api/auth-register.md). */
enum class FieldError {
    REQUIRED,
    INVALID_FORMAT,
    TOO_SHORT,
    TOO_LONG,
    INVALID_CHARACTERS,
    MISSING_LETTER,
    MISSING_DIGIT,
    ALREADY_USED,
    MISMATCH
}

sealed interface RegisterResult {
    data class Success(val account: Account) : RegisterResult

    /** The service refused one or more fields (validation or email/username already used). */
    data class Rejected(val errors: Map<RegistrationField, FieldError>) : RegisterResult

    /** The service could not be reached. */
    data object NetworkError : RegisterResult

    /** The service answered with an unexpected status or body. */
    data object ServerError : RegisterResult
}

interface AuthRepository {
    suspend fun register(form: RegistrationForm): RegisterResult
}
