package ca.cstjean.pokeledger.data.auth.mock

import ca.cstjean.pokeledger.data.auth.AuthRepositoryImpl
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.RegisterResult
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.domain.auth.RegistrationForm
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The simulated API goes through the same repository mapping as the real one. */
@OptIn(ExperimentalCoroutinesApi::class)
class MockAuthApiTest {
    private val json = NetworkModule.json()
    private val repository =
        AuthRepositoryImpl(MockAuthApi(json, TestServer().server, latencyMillis = 0), json)

    private fun form(email: String = "misty@example.com", username: String = "misty_w") =
        RegistrationForm(
            email,
            username,
            password = "Pikachu25",
            passwordConfirmation = "Pikachu25"
        )

    @Test
    fun anyOtherValue_succeeds() = runTest {
        val result = repository.register(form(email = "Misty@Example.com"))

        assertTrue(result is RegisterResult.Success)
        val account = (result as RegisterResult.Success).account
        assertEquals("misty@example.com", account.email)
        assertEquals("misty_w", account.username)
        assertTrue(account.id.isNotBlank())
    }

    @Test
    fun takenEmail_isRejected() = runTest {
        val result = repository.register(form(email = "TAKEN@pokeledger.test"))

        assertEquals(
            RegisterResult.Rejected(mapOf(RegistrationField.EMAIL to FieldError.ALREADY_USED)),
            result
        )
    }

    @Test
    fun takenUsername_isRejected() = runTest {
        val result = repository.register(form(username = "Taken"))

        assertEquals(
            RegisterResult.Rejected(mapOf(RegistrationField.USERNAME to FieldError.ALREADY_USED)),
            result
        )
    }

    @Test
    fun takenEmailAndUsername_areBothRejected() = runTest {
        val result = repository.register(
            form(email = MockAuthScenarios.TAKEN_EMAIL, username = MockAuthScenarios.TAKEN_USERNAME)
        )

        val expected = mapOf(
            RegistrationField.EMAIL to FieldError.ALREADY_USED,
            RegistrationField.USERNAME to FieldError.ALREADY_USED
        )
        assertEquals(RegisterResult.Rejected(expected), result)
    }

    @Test
    fun offlineEmail_isNetworkError() = runTest {
        assertEquals(
            RegisterResult.NetworkError,
            repository.register(form(email = MockAuthScenarios.NETWORK_ERROR_EMAIL))
        )
    }

    @Test
    fun serverErrorEmail_isServerError() = runTest {
        assertEquals(
            RegisterResult.ServerError,
            repository.register(form(email = MockAuthScenarios.SERVER_ERROR_EMAIL))
        )
    }

    @Test
    fun tooManyRequestsEmail_isTooManyRequests() = runTest {
        assertEquals(
            RegisterResult.TooManyRequests,
            repository.register(form(email = MockAuthScenarios.TOO_MANY_REQUESTS_EMAIL))
        )
    }

    @Test
    fun emptyResponseEmail_isServerError() = runTest {
        assertEquals(
            RegisterResult.ServerError,
            repository.register(form(email = MockAuthScenarios.EMPTY_RESPONSE_EMAIL))
        )
    }

    @Test
    fun injectedConstructor_simulatesLatency() = runTest {
        val api = MockAuthApi(json, TestServer().server)
        val start = testScheduler.currentTime

        AuthRepositoryImpl(api, json).register(form())

        assertTrue(testScheduler.currentTime - start > 0)
    }
}
