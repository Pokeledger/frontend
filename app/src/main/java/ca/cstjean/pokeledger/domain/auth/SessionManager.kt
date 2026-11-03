package ca.cstjean.pokeledger.domain.auth

import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Single owner of the session: restores it at launch, renews it, ends it, and tells the UI which
 * screens are allowed. Rules of docs/api/auth.md: only the server decides that a session is over
 * (a `401`), a missing network never signs the user out, and the device clock is only used to renew
 * at most once a day.
 */
@Singleton
class SessionManager @Inject constructor(
    private val store: SessionStore,
    private val repository: AuthRepository,
    private val clock: Clock
) {
    private val lock = Any()
    private var current: SavedSession? = null
    private val mutableState = MutableStateFlow<SessionState>(SessionState.Restoring)
    val state: StateFlow<SessionState> = mutableState.asStateFlow()

    /** Token to send with a request to our services, or null when signed out. */
    val token: String? get() = synchronized(lock) { current?.session?.token }

    /** Loads the saved session, if any. Without a saved session the user is signed out. */
    suspend fun restore() {
        val saved = withContext(Dispatchers.IO) { store.read() }
        synchronized(lock) {
            // A sign-in that finished while the session was being read wins.
            if (mutableState.value !is SessionState.Restoring) return
            current = saved
            mutableState.value = saved?.let { SessionState.SignedIn(it.session.user) }
                ?: SessionState.SignedOut()
        }
    }

    fun start(session: Session) = synchronized(lock) {
        val saved = SavedSession(session, clock.millis())
        current = saved
        store.write(saved)
        mutableState.value = SessionState.SignedIn(session.user)
    }

    /** Renews the session when the last renewal is a day old or more; a lost session ends it. */
    suspend fun refreshIfDue() {
        val saved = synchronized(lock) { current } ?: return
        val elapsed = clock.millis() - saved.refreshedAtMillis
        // A clock set back is not trusted: renew.
        if (elapsed in 0 until REFRESH_INTERVAL_MILLIS) return
        when (val result = repository.refresh(saved.session.token)) {
            is RefreshResult.Renewed -> renewed(saved.session, result.expiresAt)
            RefreshResult.SessionLost -> sessionLost(saved.session.token)
            RefreshResult.Unavailable -> Unit
        }
    }

    private fun renewed(session: Session, expiresAt: String) = synchronized(lock) {
        // The user may have signed out or in again while the request ran.
        if (current?.session?.token == session.token) {
            val renewed = SavedSession(session.copy(expiresAt = expiresAt), clock.millis())
            current = renewed
            store.write(renewed)
        }
    }

    /** The server refused [token]. Only that session ends: a newer sign-in is left alone. */
    fun sessionLost(token: String) = synchronized(lock) {
        if (current?.session?.token == token) {
            current = null
            store.clear()
            mutableState.value = SessionState.SignedOut(SignOutReason.SESSION_LOST)
        }
    }

    /**
     * Ends the session. The device forgets it first, so the user is on the sign-in screen at once
     * and nothing private stays reachable; the server is told afterwards, and a failure there is
     * ignored.
     */
    suspend fun signOut() {
        val token = synchronized(lock) {
            val previous = current?.session?.token
            current = null
            store.clear()
            mutableState.value = SessionState.SignedOut()
            previous
        } ?: return
        // Leaving the screen must not cancel the revocation.
        withContext(NonCancellable) {
            try {
                repository.logout(token)
            } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
                // Best effort: the token is already gone from the device.
            }
        }
    }

    private companion object {
        val REFRESH_INTERVAL_MILLIS = TimeUnit.DAYS.toMillis(1)
    }
}
