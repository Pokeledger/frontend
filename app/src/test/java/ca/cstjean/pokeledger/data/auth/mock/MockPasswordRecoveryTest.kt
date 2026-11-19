package ca.cstjean.pokeledger.data.auth.mock

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.AuthRepositoryImpl
import ca.cstjean.pokeledger.data.auth.PasswordRecoveryRepositoryImpl
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.LoginForm
import ca.cstjean.pokeledger.domain.auth.LoginResult
import ca.cstjean.pokeledger.domain.auth.PasswordResetForm
import ca.cstjean.pokeledger.domain.auth.RecoveryResult
import ca.cstjean.pokeledger.domain.auth.RefreshResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MockPasswordRecoveryTest {
    private val fixture = TestServer()
    private val json = fixture.json
    private var now = 1_000_000L
    private val recovery = recoveryOn(fixture)
    private val auth = AuthRepositoryImpl(MockAuthApi(json, fixture.server, 0), json)
    private val email = MockAuthScenarios.USER_EMAIL
    private val form = PasswordResetForm(email, "123456", "NewPassword25")

    private fun recoveryOn(server: TestServer) = PasswordRecoveryRepositoryImpl(
        MockPasswordRecoveryApi(json, server.server, 0, { now }),
        json
    )

    @Test
    fun neutralRequestForKnownAndUnknownAccounts_andCooldownForBoth() = runTest {
        listOf(email, "unknown@pokeledger.test").forEach {
            assertEquals(RecoveryResult.Success, recovery.requestCode(it))
            assertEquals(RecoveryResult.TooManyRequests, recovery.requestCode(it))
        }
        assertEquals(
            RecoveryResult.InvalidCode,
            recovery.resetPassword(form.copy(email = "unknown@pokeledger.test"))
        )
        assertEquals(RecoveryResult.Success, recovery.resetPassword(form))
    }

    @Test
    fun resetChangesLoginPersistsAndRevokesOnlyThatAccountsSessions() = runTest {
        val old = auth.login(
            LoginForm(email, MockAuthScenarios.USER_PASSWORD)
        ) as LoginResult.Success
        val other = auth.login(
            LoginForm(MockAuthScenarios.ADMIN_EMAIL, MockAuthScenarios.ADMIN_PASSWORD)
        ) as LoginResult.Success
        fixture.server.transaction { it.dataOf(old.session.user.id) }
        val dataBefore = fixture.server.transaction { it.users.toMap() }
        recovery.requestCode(email)
        val restarted = TestServer(storage = fixture.storage)
        assertEquals(RecoveryResult.Success, recoveryOn(restarted).resetPassword(form))
        val afterRestart = AuthRepositoryImpl(
            MockAuthApi(json, TestServer(storage = fixture.storage).server, 0),
            json
        )
        assertEquals(
            LoginResult.InvalidCredentials,
            afterRestart.login(LoginForm(email, MockAuthScenarios.USER_PASSWORD))
        )
        assertTrue(afterRestart.login(LoginForm(email, form.password)) is LoginResult.Success)
        assertEquals(RefreshResult.SessionLost, afterRestart.refresh(old.session.token))
        assertTrue(afterRestart.refresh(other.session.token) is RefreshResult.Renewed)
        assertEquals(
            RecoveryResult.InvalidCode,
            recoveryOn(TestServer(storage = fixture.storage)).resetPassword(form)
        )
        assertEquals(dataBefore, restarted.server.transaction { it.users.toMap() })
        val stored = fixture.storage.read().orEmpty()
        assertFalse(stored.contains("123456"))
        assertFalse(stored.contains(form.password))
    }

    @Test
    fun rejectsExpiredWrongUsedCodes_andLimitsAttempts() = runTest {
        assertEquals(RecoveryResult.InvalidCode, recovery.resetPassword(form))
        recovery.requestCode(email)
        val challenge = fixture.server.transaction { it.recoveries.getValue(email) }
        assertFalse(challenge.toString().contains(challenge.codeHash))
        assertEquals(
            RecoveryResult.InvalidPassword(FieldError.TOO_SHORT),
            recovery.resetPassword(form.copy(password = "short"))
        )
        repeat(5) {
            assertEquals(
                RecoveryResult.InvalidCode,
                recovery.resetPassword(form.copy(code = "654321"))
            )
        }
        assertEquals(RecoveryResult.TooManyRequests, recovery.resetPassword(form))
        now += 60_000
        assertEquals(RecoveryResult.Success, recovery.requestCode(email))
        now += 900_000
        assertEquals(RecoveryResult.ExpiredCode, recovery.resetPassword(form))
        assertEquals(RecoveryResult.Success, recovery.requestCode(email))
        assertEquals(RecoveryResult.Success, recovery.resetPassword(form))
        assertEquals(RecoveryResult.InvalidCode, recovery.resetPassword(form))
    }

    @Test
    fun debugScenariosUseTheSameRepositoryErrors() = runTest {
        val scenarios = mapOf(
            "offline@pokeledger.test" to RecoveryResult.NetworkError,
            "servererror@pokeledger.test" to RecoveryResult.ServerError,
            "toomany@pokeledger.test" to RecoveryResult.TooManyRequests
        )
        scenarios.forEach { (address, expected) ->
            assertEquals(expected, recovery.requestCode(address))
            assertEquals(expected, recovery.resetPassword(form.copy(email = address)))
        }
        // Like Auth, only a missing or too long email is refused; a malformed one stays neutral.
        assertEquals(RecoveryResult.Rejected, recovery.requestCode(" "))
        assertEquals(RecoveryResult.Rejected, recovery.requestCode("a".repeat(250) + "@b.ca"))
        assertEquals(RecoveryResult.Success, recovery.requestCode("not an email"))
        assertEquals(RecoveryResult.Rejected, recovery.resetPassword(form.copy(email = " ")))
        assertEquals(
            RecoveryResult.InvalidCodeField(FieldError.INVALID_FORMAT),
            recovery.resetPassword(form.copy(code = "12345"))
        )
        assertEquals(
            RecoveryResult.InvalidCodeField(FieldError.REQUIRED),
            recovery.resetPassword(form.copy(code = " "))
        )
        assertEquals(
            RecoveryResult.InvalidPassword(FieldError.REQUIRED),
            recovery.resetPassword(form.copy(password = ""))
        )
        recovery.requestCode(email)
        assertEquals(
            RecoveryResult.ExpiredCode,
            recovery.resetPassword(form.copy(code = "000000"))
        )
    }
}
