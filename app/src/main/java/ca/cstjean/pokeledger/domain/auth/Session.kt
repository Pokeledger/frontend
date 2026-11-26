package ca.cstjean.pokeledger.domain.auth

/** Role of the signed-in user. The server enforces it on every request; the app only adapts the UI. */
enum class UserRole {
    USER,
    ADMIN;

    companion object {
        /** An unknown value is treated as a regular user (docs/api/auth.md). */
        fun fromContract(value: String): UserRole = if (value == "admin") ADMIN else USER
    }
}

data class SessionUser(val id: String, val username: String, val role: UserRole)

/**
 * Session granted by the Auth service. The token is opaque: the app never decodes, displays or
 * logs it, so [toString] masks it. [expiresAt] (ISO 8601) is informative only: only the server knows
 * whether the session is still valid.
 */
data class Session(val token: String, val expiresAt: String, val user: SessionUser) {
    override fun toString() = "Session(token=${Secrets.MASK}, expiresAt=$expiresAt, user=$user)"
}

/** A session as kept on the device, with when it was last renewed (device clock, throttling only). */
data class SavedSession(val session: Session, val refreshedAtMillis: Long)

/** Where the session lives between launches. Implemented with the Android Keystore. */
interface SessionStore {
    /** The saved session, or null when there is none or it cannot be read (then it is erased). */
    fun read(): SavedSession?

    fun write(saved: SavedSession)

    fun clear()
}

/** Why the user was brought back to the sign-in screen without asking for it. */
enum class SignOutReason {
    SESSION_LOST,

    /** The user deleted the account. */
    ACCOUNT_DELETED
}

sealed interface SessionState {
    data object Restoring : SessionState

    data class SignedOut(val reason: SignOutReason? = null) : SessionState

    data class SignedIn(val user: SessionUser) : SessionState
}
