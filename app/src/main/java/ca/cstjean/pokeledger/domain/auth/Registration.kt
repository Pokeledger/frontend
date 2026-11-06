package ca.cstjean.pokeledger.domain.auth

object Secrets {
    /** Replaces secrets in toString(), so they never reach logs, crash reports or assertion messages. */
    const val MASK = "***"
}

/** What the user typed in the sign-up form. Only [email] and [username] may outlive the screen. */
data class RegistrationForm(
    val email: String,
    val username: String,
    val password: String,
    val passwordConfirmation: String
) {
    override fun toString() =
        "RegistrationForm(email=$email, username=$username, password=${Secrets.MASK}, " +
            "passwordConfirmation=${Secrets.MASK})"
}

/** Account returned by the Auth service; it never contains a secret. */
data class Account(val id: String, val email: String, val username: String)

enum class RegistrationField { EMAIL, USERNAME, PASSWORD, PASSWORD_CONFIRMATION }

/** Reasons a field is refused, shared by the local validation and the Auth service (docs/api/auth.md). */
enum class FieldError {
    REQUIRED,
    INVALID_FORMAT,
    TOO_SHORT,
    TOO_LONG,
    INVALID_CHARACTERS,
    ALREADY_USED,

    /** Form only: the confirmation differs from the password. */
    MISMATCH,

    /** Code sent by the service that this version of the app does not know. */
    UNKNOWN
}

sealed interface RegisterResult {
    data class Success(val account: Account) : RegisterResult

    /** The service refused one or more fields (validation or email/username already used). */
    data class Rejected(val errors: Map<RegistrationField, FieldError>) : RegisterResult

    /** Too many attempts from this device: the user tries again later, nothing retries automatically. */
    data object TooManyRequests : RegisterResult

    /** The service could not be reached. */
    data object NetworkError : RegisterResult

    /** The service answered with an unexpected status or body. */
    data object ServerError : RegisterResult
}

/** What the user typed in the sign-in form: an email or a username, and the password as typed. */
data class LoginForm(val identifier: String, val password: String) {
    override fun toString() = "LoginForm(identifier=$identifier, password=${Secrets.MASK})"
}

sealed interface LoginResult {
    data class Success(val session: Session) : LoginResult

    /** Wrong password or unknown account: the service does not say which. */
    data object InvalidCredentials : LoginResult

    /** Too many attempts: the user tries again later, nothing retries automatically. */
    data object TooManyRequests : LoginResult

    /** The service could not be reached. */
    data object NetworkError : LoginResult

    /** The service answered with an unexpected status or body. */
    data object ServerError : LoginResult
}

sealed interface RefreshResult {
    /** The session is renewed until [expiresAt]. */
    data class Renewed(val expiresAt: String) : RefreshResult

    /** The service no longer accepts the token: expired or revoked. */
    data object SessionLost : RefreshResult

    /** No answer or an unexpected one: the token is kept and renewal is tried again later. */
    data object Unavailable : RefreshResult
}

interface AuthRepository {
    suspend fun register(form: RegistrationForm): RegisterResult

    suspend fun login(form: LoginForm): LoginResult

    suspend fun refresh(token: String): RefreshResult

    /** Closes the session on the server. Best effort: the caller erases the token whatever happens. */
    suspend fun logout(token: String)
}
