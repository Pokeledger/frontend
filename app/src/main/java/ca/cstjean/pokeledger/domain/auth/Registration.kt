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

    data object NetworkError : RegisterResult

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

    data object NetworkError : LoginResult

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

    /** Deletes the account of [token] for good, confirmed by its [password] (RM-ACC-11). */
    suspend fun deleteAccount(token: String, password: String): DeleteAccountResult
}

sealed interface DeleteAccountResult {
    /** The account, all its sessions and (within a minute, on Core) all its data are gone. */
    data object Deleted : DeleteAccountResult

    /** Wrong password: nothing is deleted and the session stays. */
    data object WrongPassword : DeleteAccountResult

    /** The session is no longer valid (or the account was already deleted). */
    data object SessionLost : DeleteAccountResult

    data object TooManyRequests : DeleteAccountResult

    data object NetworkError : DeleteAccountResult

    data object ServerError : DeleteAccountResult
}
