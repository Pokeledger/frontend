package ca.cstjean.pokeledger.domain.auth

import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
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
class SessionManager(
    private val store: SessionStore,
    private val repository: AuthRepository,
    private val clock: Clock,
    private val io: CoroutineDispatcher
) {
    @Inject
    constructor(store: SessionStore, repository: AuthRepository, clock: Clock) :
        this(store, repository, clock, Dispatchers.IO)

    private val lock = Any()

    // Serializes the slow store operations (Keystore, disk); taken before [lock], never inside it.
    private val storeLock = Any()
    private var current: SavedSession? = null
    private val mutableState = MutableStateFlow<SessionState>(SessionState.Restoring)
    val state: StateFlow<SessionState> = mutableState.asStateFlow()

    /** Token to send with a request to our services, or null when signed out. */
    val token: String? get() = synchronized(lock) { current?.session?.token }

    /** Loads the saved session, if any. Without a saved session the user is signed out. */
    suspend fun restore() {
        val saved = withContext(io) { synchronized(storeLock) { store.read() } }
        synchronized(lock) {
            // A sign-in that finished while the session was being read wins.
            if (mutableState.value !is SessionState.Restoring) return
            current = saved
            mutableState.value = saved?.let { SessionState.SignedIn(it.session.user) }
                ?: SessionState.SignedOut()
        }
    }

    suspend fun start(session: Session) {
        synchronized(lock) {
            current = SavedSession(session, clock.millis())
            mutableState.value = SessionState.SignedIn(session.user)
        }
        persist()
    }

    /** Renews the session when the last renewal is a day old or more; a lost session ends it. */
    suspend fun refreshIfDue() {
        val saved = synchronized(lock) { current } ?: return
        val elapsed = clock.millis() - saved.refreshedAtMillis
        // A clock set back is not trusted: renew.
        if (elapsed in 0 until REFRESH_INTERVAL_MILLIS) return
        val changed = when (val result = repository.refresh(saved.session.token)) {
            is RefreshResult.Renewed -> renewed(saved.session, result.expiresAt)
            RefreshResult.SessionLost -> forget(saved.session.token)
            RefreshResult.Unavailable -> false
        }
        if (changed) persist()
    }

    private fun renewed(session: Session, expiresAt: String): Boolean = synchronized(lock) {
        // The user may have signed out or in again while the request ran.
        val same = current?.session?.token == session.token
        if (same) current = SavedSession(session.copy(expiresAt = expiresAt), clock.millis())
        same
    }

    /**
     * The server refused [token]. Only that session ends: a newer sign-in is left alone. Called by the
     * HTTP stack on its own thread, so the store is cleared right away.
     */
    fun sessionLost(token: String) {
        if (forget(token)) persistNow()
    }

    private fun forget(token: String, reason: SignOutReason = SignOutReason.SESSION_LOST): Boolean =
        synchronized(lock) {
            val same = current?.session?.token == token
            if (same) {
                current = null
                mutableState.value = SessionState.SignedOut(reason)
            }
            same
        }

    /**
     * Deletes the account of the session, confirmed by its [password]. Once deleted, or when the server no longer
     * knows the session, the device forgets it; a wrong password leaves everything as it is.
     */
    suspend fun deleteAccount(password: String): DeleteAccountResult {
        val token = token ?: return DeleteAccountResult.SessionLost
        val result = repository.deleteAccount(token, password)
        val forgotten = when (result) {
            DeleteAccountResult.Deleted -> forget(token, SignOutReason.ACCOUNT_DELETED)
            DeleteAccountResult.SessionLost -> forget(token)
            else -> false
        }
        if (forgotten) persist()
        return result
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
            mutableState.value = SessionState.SignedOut()
            previous
        } ?: return
        // Leaving the screen must not cancel the erasure nor the revocation.
        withContext(NonCancellable) {
            persist()
            try {
                repository.logout(token)
            } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
                // Best effort: the token is already gone from the device.
            }
        }
    }

    // Not cancellable: the state already says so, the disk must follow even if the caller leaves.
    private suspend fun persist() = withContext(NonCancellable + io) { persistNow() }

    // Writes the session held now, whatever happened meanwhile: the last write always matches it.
    private fun persistNow() = synchronized(storeLock) {
        val saved = synchronized(lock) { current }
        if (saved == null) store.clear() else store.write(saved)
    }

    private companion object {
        val REFRESH_INTERVAL_MILLIS = TimeUnit.DAYS.toMillis(1)
    }
}
