package ca.cstjean.pokeledger.data.auth

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.remote.AccountDto
import ca.cstjean.pokeledger.data.auth.remote.AuthApi
import ca.cstjean.pokeledger.data.auth.remote.DeleteAccountRequestDto
import ca.cstjean.pokeledger.data.auth.remote.LoginRequestDto
import ca.cstjean.pokeledger.data.auth.remote.LoginResponseDto
import ca.cstjean.pokeledger.data.auth.remote.RefreshResponseDto
import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.auth.Account
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.RegisterResult
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.domain.auth.RegistrationForm
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/** Real HTTP calls against a local server returning the payloads of docs/api/auth.md. */
// Robolectric records android.util.Log, to check what the repository logs.
@RunWith(AndroidJUnit4::class)
class AuthRepositoryImplTest {
    private val server = MockWebServer()
    private val json = NetworkModule.json()
    private val form = RegistrationForm(
        email = " Ash@Example.com ",
        username = " ash_ketchum ",
        password = "Pikachu25",
        passwordConfirmation = "Pikachu25"
    )

    @Before
    fun setUp() {
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun repository(): AuthRepositoryImpl {
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create<AuthApi>()
        return AuthRepositoryImpl(api, json)
    }

    private fun enqueue(code: Int, body: String) {
        server.enqueue(
            MockResponse.Builder().code(
                code
            ).addHeader("Content-Type", "application/json").body(body).build()
        )
    }

    @Test
    fun created_returnsAccountAndSendsTrimmedContract() = runTest {
        enqueue(
            201,
            """{"id":"6f1c","email":"ash@example.com","username":"ash_ketchum",""" +
                """"createdAt":"2026-11-01T12:00:00.000Z","extra":1}"""
        )

        val result = repository().register(form)

        assertEquals(
            RegisterResult.Success(Account("6f1c", "ash@example.com", "ash_ketchum")),
            result
        )
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/auth/register", request.url.encodedPath)
        val sent = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals(setOf("email", "username", "password"), sent.keys)
        assertEquals("Ash@Example.com", sent.getValue("email").jsonPrimitive.content)
        assertEquals("ash_ketchum", sent.getValue("username").jsonPrimitive.content)
    }

    @Test
    fun validationFailure_keepsTheFirstErrorOfEachField() = runTest {
        enqueue(
            400,
            """{"statusCode":400,"code":"VALIDATION_FAILED","message":"Invalid fields.",""" +
                """"errors":[{"field":"email","code":"INVALID_FORMAT"},""" +
                """{"field":"username","code":"TOO_SHORT"},""" +
                """{"field":"password","code":"TOO_SHORT"},""" +
                """{"field":"password","code":"INVALID_CHARACTERS"},""" +
                """{"field":"nickname","code":"REQUIRED"},""" +
                """{"field":"username","code":"SOMETHING_NEW"}]}"""
        )

        val result = repository().register(form)

        val expected = mapOf(
            RegistrationField.EMAIL to FieldError.INVALID_FORMAT,
            RegistrationField.USERNAME to FieldError.TOO_SHORT,
            RegistrationField.PASSWORD to FieldError.TOO_SHORT
        )
        assertEquals(RegisterResult.Rejected(expected), result)
    }

    @Test
    fun unknownCode_isKeptAsUnknown() = runTest {
        enqueue(
            400,
            """{"statusCode":400,"code":"VALIDATION_FAILED",""" +
                """"errors":[{"field":"email","code":"DISPOSABLE_DOMAIN"}]}"""
        )

        val result = repository().register(form)

        assertEquals(
            RegisterResult.Rejected(mapOf(RegistrationField.EMAIL to FieldError.UNKNOWN)),
            result
        )
    }

    @Test
    fun unexpectedFailure_isServerErrorAndLogsOnlyItsType() = runTest {
        val failure = IllegalStateException("Request body: ${form.password}")
        val repository = AuthRepositoryImpl(ThrowingAuthApi(failure), json)

        assertEquals(RegisterResult.ServerError, repository.register(form))
        val logs = ShadowLog.getLogsForTag("AuthRepository")
        assertEquals(1, logs.size)
        assertEquals("Unexpected sign-up failure: java.lang.IllegalStateException", logs[0].msg)
        assertNull(logs[0].throwable)
    }

    @Test
    fun cancellation_isNotSwallowed() = runTest {
        val repository = AuthRepositoryImpl(ThrowingAuthApi(CancellationException("Left")), json)

        val thrown = runCatching { repository.register(form) }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
    }

    private class ThrowingAuthApi(private val failure: Exception) : AuthApi {
        override suspend fun register(body: RegisterRequestDto): Response<AccountDto> =
            throw failure

        override suspend fun login(body: LoginRequestDto): Response<LoginResponseDto> =
            throw failure

        override suspend fun refresh(bearer: String): Response<RefreshResponseDto> = throw failure

        override suspend fun logout(bearer: String): Response<Unit> = throw failure

        override suspend fun deleteAccount(
            bearer: String,
            body: DeleteAccountRequestDto
        ): Response<Unit> = throw failure
    }

    @Test
    fun conflict_mapsAlreadyUsedFields() = runTest {
        enqueue(
            409,
            """{"statusCode":409,"code":"ACCOUNT_CONFLICT","message":"Already used.","errors":[""" +
                """{"field":"email","code":"ALREADY_USED"},{"field":"username","code":"ALREADY_USED"}]}"""
        )

        val result = repository().register(form)

        val expected = mapOf(
            RegistrationField.EMAIL to FieldError.ALREADY_USED,
            RegistrationField.USERNAME to FieldError.ALREADY_USED
        )
        assertEquals(RegisterResult.Rejected(expected), result)
    }

    @Test
    fun clientOnlyCodeFromServer_isUnknown() = runTest {
        enqueue(
            400,
            """{"statusCode":400,"code":"VALIDATION_FAILED","errors":[{"field":"password","code":"MISMATCH"}]}"""
        )

        val result = repository().register(form)

        assertEquals(
            RegisterResult.Rejected(mapOf(RegistrationField.PASSWORD to FieldError.UNKNOWN)),
            result
        )
    }

    @Test
    fun conflictWithoutFieldErrors_isServerError() = runTest {
        enqueue(409, """{"statusCode":409,"code":"ACCOUNT_CONFLICT","message":"Already used."}""")

        assertEquals(RegisterResult.ServerError, repository().register(form))
    }

    @Test
    fun badRequestWithoutBody_isServerError() = runTest {
        enqueue(400, "")

        assertEquals(RegisterResult.ServerError, repository().register(form))
    }

    @Test
    fun internalError_isServerError() = runTest {
        enqueue(
            500,
            """{"statusCode":500,"code":"INTERNAL_ERROR","message":"Internal server error."}"""
        )

        assertEquals(RegisterResult.ServerError, repository().register(form))
    }

    @Test
    fun tooManyRequests_isReportedAsSuch() = runTest {
        enqueue(
            429,
            """{"statusCode":429,"code":"TOO_MANY_REQUESTS","message":"Too many requests."}"""
        )

        assertEquals(RegisterResult.TooManyRequests, repository().register(form))
    }

    @Test
    fun malformedSuccessBody_isServerError() = runTest {
        enqueue(201, """{"id":"6f1c"}""")

        assertEquals(RegisterResult.ServerError, repository().register(form))
    }

    @Test
    fun malformedErrorBody_isServerError() = runTest {
        enqueue(409, "<html>Conflict</html>")

        assertEquals(RegisterResult.ServerError, repository().register(form))
    }

    @Test
    fun unreachableServer_isNetworkError() = runTest {
        val repository = repository()
        server.close()

        assertEquals(RegisterResult.NetworkError, repository.register(form))
    }
}
