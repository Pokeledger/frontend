package ca.cstjean.pokeledger.domain.auth

import ca.cstjean.pokeledger.ui.register.FakeAuthRepository
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionManagerTest {
    private val store = FakeSessionStore()
    private val repository = FakeAuthRepository()
    private val clock = MutableClock()
    private val manager = SessionManager(store, repository, clock)
    private val day = TimeUnit.DAYS.toMillis(1)

    @Test
    fun deleteAccount_forgetsTheSessionAndSaysWhy() = runTest {
        manager.start(testSession())

        assertEquals(DeleteAccountResult.Deleted, manager.deleteAccount("secret"))

        assertEquals(listOf("token-1" to "secret"), repository.deletions)
        assertEquals(SessionState.SignedOut(SignOutReason.ACCOUNT_DELETED), manager.state.value)
        assertNull(manager.token)
        assertNull(store.saved)
    }

    @Test
    fun deleteAccount_withAWrongPassword_keepsTheSession() = runTest {
        manager.start(testSession())
        repository.deleteResult = DeleteAccountResult.WrongPassword

        assertEquals(DeleteAccountResult.WrongPassword, manager.deleteAccount("bad"))

        assertEquals(SessionState.SignedIn(testUser), manager.state.value)
        assertEquals("token-1", manager.token)
    }

    @Test
    fun deleteAccount_onALostSession_signsOutAsLost() = runTest {
        manager.start(testSession())
        repository.deleteResult = DeleteAccountResult.SessionLost

        manager.deleteAccount("pw")

        assertEquals(SessionState.SignedOut(SignOutReason.SESSION_LOST), manager.state.value)
    }

    @Test
    fun beforeRestore_theSessionIsBeingRead() {
        assertEquals(SessionState.Restoring, manager.state.value)
    }

    @Test
    fun restore_withoutSavedSession_signsOut() = runTest {
        manager.restore()

        assertEquals(SessionState.SignedOut(), manager.state.value)
        assertNull(manager.token)
    }

    @Test
    fun restore_withSavedSession_signsInWithoutTheNetwork() = runTest {
        store.saved = SavedSession(testSession(), refreshedAtMillis = clock.now)

        manager.restore()

        assertEquals(SessionState.SignedIn(testUser), manager.state.value)
        assertEquals("token-1", manager.token)
        assertTrue(repository.refreshed.isEmpty())
    }

    @Test
    fun restore_doesNotUndoASignInThatFinishedFirst() = runTest {
        manager.start(testSession("fresh"))
        store.saved = SavedSession(testSession("old"), refreshedAtMillis = 0)

        manager.restore()

        assertEquals("fresh", manager.token)
        assertEquals(SessionState.SignedIn(testUser), manager.state.value)
    }

    @Test
    fun start_savesTheSessionAndSignsIn() = runTest {
        manager.start(testSession())

        assertEquals(SavedSession(testSession(), clock.now), store.saved)
        assertEquals(SessionState.SignedIn(testUser), manager.state.value)
        assertEquals("token-1", manager.token)
    }

    @Test
    fun theStoreIsWrittenAndClearedOffTheCallingThread() = runTest {
        val caller = Thread.currentThread()
        val threads = mutableListOf<Thread>()
        val recording = object : SessionStore by store {
            override fun write(saved: SavedSession) {
                threads += Thread.currentThread()
                store.write(saved)
            }

            override fun clear() {
                threads += Thread.currentThread()
                store.clear()
            }
        }
        val subject = SessionManager(recording, repository, clock)

        subject.start(testSession())
        assertEquals("token-1", subject.token)
        subject.signOut()

        assertEquals(2, threads.size)
        assertTrue(threads.none { it == caller })
        assertNull(store.saved)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun start_isSavedEvenWhenTheCallerIsCancelledBeforeTheWrite() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val subject = SessionManager(store, repository, clock, io)

        val caller = launch(Dispatchers.Unconfined) { subject.start(testSession()) }
        caller.cancel()
        advanceUntilIdle()

        assertEquals(SavedSession(testSession(), clock.now), store.saved)
    }

    @Test
    fun refresh_withoutSession_doesNothing() = runTest {
        manager.refreshIfDue()

        assertTrue(repository.refreshed.isEmpty())
    }

    @Test
    fun refresh_lessThanADayAfterTheLastOne_isSkipped() = runTest {
        manager.start(testSession())
        clock.now += day - 1

        manager.refreshIfDue()

        assertTrue(repository.refreshed.isEmpty())
    }

    @Test
    fun refresh_aDayLater_renewsAndKeepsTheSameToken() = runTest {
        manager.start(testSession())
        clock.now += day
        repository.refreshResult = RefreshResult.Renewed("2027-02-02T09:30:00.000Z")

        manager.refreshIfDue()

        assertEquals(listOf("token-1"), repository.refreshed)
        val saved = store.saved!!
        assertEquals("token-1", saved.session.token)
        assertEquals("2027-02-02T09:30:00.000Z", saved.session.expiresAt)
        assertEquals(clock.now, saved.refreshedAtMillis)
        assertEquals(SessionState.SignedIn(testUser), manager.state.value)
    }

    @Test
    fun refresh_withTheClockSetBack_stillRenews() = runTest {
        manager.start(testSession())
        clock.now -= day
        repository.refreshResult = RefreshResult.Renewed("2027-02-02T09:30:00.000Z")

        manager.refreshIfDue()

        assertEquals(1, repository.refreshed.size)
    }

    @Test
    fun refresh_withoutNetwork_keepsTheSession() = runTest {
        manager.start(testSession())
        clock.now += 90 * day
        repository.refreshResult = RefreshResult.Unavailable

        manager.refreshIfDue()

        assertEquals(SessionState.SignedIn(testUser), manager.state.value)
        assertEquals("token-1", manager.token)
        assertEquals(0, store.clears)
    }

    @Test
    fun refresh_refusedByTheServer_endsTheSessionWithAReason() = runTest {
        manager.start(testSession())
        clock.now += day
        repository.refreshResult = RefreshResult.SessionLost

        manager.refreshIfDue()

        assertEquals(SessionState.SignedOut(SignOutReason.SESSION_LOST), manager.state.value)
        assertNull(manager.token)
        assertNull(store.saved)
    }

    @Test
    fun refresh_finishingAfterASignOut_doesNotResurrectTheSession() = runTest {
        lateinit var subject: SessionManager
        val signingOutWhileRenewing = object : AuthRepositoryDelegate(repository) {
            override suspend fun refresh(token: String): RefreshResult {
                subject.signOut()
                return RefreshResult.Renewed("2027-02-02T09:30:00.000Z")
            }
        }
        subject = SessionManager(store, signingOutWhileRenewing, clock)
        subject.start(testSession())
        clock.now += day

        subject.refreshIfDue()

        assertEquals(SessionState.SignedOut(), subject.state.value)
        assertNull(subject.token)
        assertNull(store.saved)
    }

    @Test
    fun sessionLost_endsOnlyTheSessionThatWasRefused() = runTest {
        manager.start(testSession("current"))

        manager.sessionLost("an-older-token")
        assertEquals("current", manager.token)
        assertEquals(0, store.clears)

        manager.sessionLost("current")
        assertNull(manager.token)
        assertEquals(SessionState.SignedOut(SignOutReason.SESSION_LOST), manager.state.value)
        assertNull(store.saved)
    }

    @Test
    fun signOut_erasesTheSessionThenClosesItOnTheServer() = runTest {
        manager.start(testSession())

        manager.signOut()

        assertEquals(SessionState.SignedOut(), manager.state.value)
        assertNull(manager.token)
        assertNull(store.saved)
        assertEquals(listOf("token-1"), repository.loggedOut)
    }

    @Test
    fun signOut_succeedsEvenWhenTheServerCannotBeReached() = runTest {
        manager.start(testSession())
        repository.logoutFailure = IOException("offline")

        manager.signOut()

        assertEquals(SessionState.SignedOut(), manager.state.value)
        assertNull(store.saved)
    }

    @Test
    fun signOut_withoutSession_callsNothing() = runTest {
        manager.signOut()

        assertTrue(repository.loggedOut.isEmpty())
        assertEquals(SessionState.SignedOut(), manager.state.value)
    }
}

/** Forwards everything to [delegate]; a test overrides the call it wants to change. */
open class AuthRepositoryDelegate(private val delegate: AuthRepository) : AuthRepository by delegate
