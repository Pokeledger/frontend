package ca.cstjean.pokeledger.data.auth.mock

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.AuthRepositoryImpl
import ca.cstjean.pokeledger.data.common.mock.InMemoryMockStorage
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.LoginForm
import ca.cstjean.pokeledger.domain.auth.LoginResult
import ca.cstjean.pokeledger.domain.auth.RefreshResult
import ca.cstjean.pokeledger.domain.auth.RegisterResult
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.domain.auth.RegistrationForm
import ca.cstjean.pokeledger.domain.auth.UserRole
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Sign-in scenarios of the simulated API, through the same repository mapping as the real one. */
// Robolectric provides android.util.Log, used when saved data cannot be read.
@RunWith(AndroidJUnit4::class)
class MockAuthSessionTest {
    private val json = NetworkModule.json()
    private val storage = InMemoryMockStorage()
    private val repository = repositoryOn(storage)

    // A new simulated server on the same storage: what the app finds after a restart.
    private fun repositoryOn(storage: InMemoryMockStorage) =
        AuthRepositoryImpl(MockAuthApi(json, TestServer(storage = storage).server, 0), json)

    @Test
    fun anAccountAndItsSession_surviveARestart() = runTest {
        val form = RegistrationForm("brock@pokeledger.test", "Brock", "Onix12345", "Onix12345")
        repository.register(form)
        val opened = session("brock@pokeledger.test", "Onix12345")

        val restarted = repositoryOn(storage)

        assertTrue(restarted.refresh(opened.token) is RefreshResult.Renewed)
        assertTrue(restarted.login(LoginForm("Brock", "Onix12345")) is LoginResult.Success)
        assertEquals(
            RegisterResult.Rejected(
                mapOf(
                    RegistrationField.EMAIL to FieldError.ALREADY_USED,
                    RegistrationField.USERNAME to FieldError.ALREADY_USED
                )
            ),
            restarted.register(form.copy(username = "brock"))
        )
    }

    @Test
    fun unreadableSavedData_startsAgainFromTheSeed() = runTest {
        val broken = repositoryOn(InMemoryMockStorage("not json"))

        assertTrue(
            broken.login(
                LoginForm(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
            ) is LoginResult.Success
        )
    }

    private suspend fun login(
        identifier: String,
        password: String = MockAuthScenarios.USER_PASSWORD
    ) = repository.login(LoginForm(identifier, password))

    private suspend fun session(
        identifier: String,
        password: String = MockAuthScenarios.USER_PASSWORD
    ) = (login(identifier, password) as LoginResult.Success).session

    @Test
    fun readyMadeUser_signsInWithEmailOrUsername_inAnyCase() = runTest {
        val byEmail = session("ASH@pokeledger.test")
        val byUsername = session("ash_ketchum")

        assertEquals("Ash_Ketchum", byEmail.user.username)
        assertEquals(UserRole.USER, byEmail.user.role)
        assertEquals(byEmail.user.id, byUsername.user.id)
        assertNotEquals(byEmail.token, byUsername.token)
    }

    @Test
    fun readyMadeAdmin_hasTheAdminRole() = runTest {
        val admin = session(MockAuthScenarios.ADMIN_EMAIL, MockAuthScenarios.ADMIN_PASSWORD)

        assertEquals(UserRole.ADMIN, admin.user.role)
    }

    @Test
    fun wrongPasswordOrUnknownAccount_areTheSameRefusal() = runTest {
        assertEquals(
            LoginResult.InvalidCredentials,
            login(MockAuthScenarios.USER_EMAIL, "pikachu25")
        )
        assertEquals(LoginResult.InvalidCredentials, login("nobody@pokeledger.test"))
    }

    @Test
    fun anAccountCreatedBySignUp_canSignIn() = runTest {
        val form = RegistrationForm("misty@pokeledger.test", "Misty", "Staryu1234", "Staryu1234")
        assertTrue(repository.register(form) is RegisterResult.Success)

        val session = session("Misty", "Staryu1234")

        assertEquals("Misty", session.user.username)
    }

    @Test
    fun scenarioValues_triggerTheirResponse() = runTest {
        assertEquals(LoginResult.NetworkError, login(MockAuthScenarios.NETWORK_ERROR_EMAIL))
        assertEquals(LoginResult.ServerError, login(MockAuthScenarios.SERVER_ERROR_EMAIL))
        assertEquals(LoginResult.TooManyRequests, login(MockAuthScenarios.TOO_MANY_REQUESTS_EMAIL))
        assertEquals(LoginResult.ServerError, login(MockAuthScenarios.EMPTY_RESPONSE_EMAIL))
    }

    @Test
    fun renewal_works_untilTheSessionIsClosed() = runTest {
        val session = session(MockAuthScenarios.USER_EMAIL)

        assertTrue(repository.refresh(session.token) is RefreshResult.Renewed)

        repository.logout(session.token)
        assertEquals(RefreshResult.SessionLost, repository.refresh(session.token))
    }

    @Test
    fun anUnknownToken_isALostSession() = runTest {
        assertEquals(RefreshResult.SessionLost, repository.refresh("garbage"))
    }

    @Test
    fun signingOutOneSession_leavesTheOthers() = runTest {
        val first = session(MockAuthScenarios.USER_EMAIL)
        val second = session(MockAuthScenarios.USER_EMAIL)

        repository.logout(first.token)

        assertTrue(repository.refresh(second.token) is RefreshResult.Renewed)
    }

    @Test
    fun theExpiringAccount_signsIn_thenIsRefusedAtTheNextRenewal() = runTest {
        val session = session(MockAuthScenarios.EXPIRING_EMAIL)

        assertEquals(RefreshResult.SessionLost, repository.refresh(session.token))
    }
}
