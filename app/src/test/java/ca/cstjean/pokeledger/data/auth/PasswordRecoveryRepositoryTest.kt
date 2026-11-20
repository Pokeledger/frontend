package ca.cstjean.pokeledger.data.auth

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.remote.PasswordRecoveryApi
import ca.cstjean.pokeledger.data.auth.remote.PasswordResetRequestDto
import ca.cstjean.pokeledger.data.auth.remote.RecoveryRequestDto
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.PasswordResetForm
import ca.cstjean.pokeledger.domain.auth.RecoveryResult
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

@RunWith(AndroidJUnit4::class)
class PasswordRecoveryRepositoryTest {
    private val server = MockWebServer()
    private val json = NetworkModule.json()
    private val form = PasswordResetForm(" Ash@Example.com ", " 123456 ", "Password25 ")
    private lateinit var repository: PasswordRecoveryRepositoryImpl

    @Before
    fun setUp() {
        server.start()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().retryOnConnectionFailure(false).build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build().create<PasswordRecoveryApi>()
        repository = PasswordRecoveryRepositoryImpl(api, json)
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun enqueue(status: Int, body: String = "") {
        server.enqueue(
            MockResponse.Builder().code(status).addHeader("Content-Type", "application/json")
                .body(body).build()
        )
    }

    @Test
    fun sendsProposedRoutesAndBodies_withoutConfirmationOrAuthorization() = runTest {
        enqueue(202)
        assertEquals(RecoveryResult.Success, repository.requestCode(form.email))
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/auth/forgot-password", request.url.encodedPath)
        assertEquals("""{"email":"ash@example.com"}""", request.body?.utf8())
        assertEquals(null, request.headers["Authorization"])
        enqueue(204)
        assertEquals(RecoveryResult.Success, repository.resetPassword(form))
        val reset = server.takeRequest()
        assertEquals("POST", reset.method)
        assertEquals("/auth/reset-password", reset.url.encodedPath)
        assertEquals(
            """{"email":"ash@example.com","code":"123456","password":"Password25 "}""",
            reset.body?.utf8()
        )
        assertEquals(null, reset.headers["Authorization"])
    }

    // Bodies as Auth's ApiExceptionFilter writes them (pokeledger-auth, develop).
    private fun validationFailed(field: String, code: String) =
        """{"statusCode":400,"code":"VALIDATION_FAILED","message":"Invalid fields.",""" +
            """"errors":[{"field":"$field","code":"$code"}]}"""

    @Test
    fun mapsAuthValidationFailed_toTheRefusedField() = runTest {
        mapOf(
            validationFailed("password", "TOO_SHORT") to
                RecoveryResult.InvalidPassword(FieldError.TOO_SHORT),
            validationFailed("password", "TOO_LONG") to
                RecoveryResult.InvalidPassword(FieldError.TOO_LONG),
            validationFailed("password", "INVALID_CHARACTERS") to
                RecoveryResult.InvalidPassword(FieldError.INVALID_CHARACTERS),
            validationFailed("password", "SOMETHING_NEW") to
                RecoveryResult.InvalidPassword(FieldError.UNKNOWN),
            validationFailed("code", "INVALID_FORMAT") to
                RecoveryResult.InvalidCodeField(FieldError.INVALID_FORMAT),
            validationFailed("code", "REQUIRED") to
                RecoveryResult.InvalidCodeField(FieldError.REQUIRED),
            """{"statusCode":400,"code":"VALIDATION_FAILED","errors":[""" +
                """{"field":"code","code":"INVALID_FORMAT"},""" +
                """{"field":"password","code":"REQUIRED"}]}""" to
                RecoveryResult.InvalidPassword(FieldError.REQUIRED),
            validationFailed("email", "TOO_LONG") to RecoveryResult.Rejected,
            """{"statusCode":400,"code":"VALIDATION_FAILED","message":"Invalid request."}""" to
                RecoveryResult.Rejected,
            // The former proposed code is not Auth's: it is no longer read as a field refusal.
            """{"statusCode":400,"code":"VALIDATION_ERROR","errors":[""" +
                """{"field":"password","code":"TOO_SHORT"}]}""" to RecoveryResult.ServerError
        ).forEach { (body, expected) ->
            enqueue(400, body)
            assertEquals(body, expected, repository.resetPassword(form))
        }
    }

    @Test
    fun mapsErrorsStrictly_andNeverTreatsUnexpectedSuccessAsCompletion() = runTest {
        val cases = listOf(
            Triple(
                400,
                """{"statusCode":400,"code":"INVALID_CODE","message":"Invalid or unusable code."}""",
                RecoveryResult.InvalidCode
            ),
            Triple(
                410,
                """{"statusCode":410,"code":"EXPIRED_CODE","message":"The code has expired."}""",
                RecoveryResult.ExpiredCode
            ),
            Triple(403, "", RecoveryResult.ServerError),
            Triple(429, "", RecoveryResult.TooManyRequests),
            Triple(500, "", RecoveryResult.ServerError),
            Triple(200, "{}", RecoveryResult.ServerError),
            Triple(400, "not json", RecoveryResult.ServerError),
            Triple(410, """{"statusCode":410,"code":"UNKNOWN"}""", RecoveryResult.ServerError),
            Triple(400, """{"statusCode":400,"code":"EXPIRED_CODE"}""", RecoveryResult.ServerError)
        )
        cases.forEach { (status, body, expected) ->
            enqueue(status, body)
            assertEquals(expected, repository.resetPassword(form))
        }
        mapOf(
            400 to RecoveryResult.Rejected,
            403 to RecoveryResult.ServerError,
            429 to RecoveryResult.TooManyRequests,
            500 to RecoveryResult.ServerError,
            200 to RecoveryResult.ServerError
        ).forEach { (status, expected) ->
            enqueue(status)
            assertEquals(expected, repository.requestCode(form.email))
        }
    }

    @Test
    fun propagatesCancellationAndMasksSecretsEvenOnUnexpectedFailures() = runTest {
        var failure: RuntimeException = IllegalStateException("123456 Password25")
        val api = object : PasswordRecoveryApi {
            override suspend fun requestCode(body: RecoveryRequestDto): Response<Unit> =
                throw IOException("network unavailable")

            override suspend fun resetPassword(body: PasswordResetRequestDto): Response<Unit> =
                throw failure
        }
        val guarded = PasswordRecoveryRepositoryImpl(api, json)
        assertEquals(RecoveryResult.NetworkError, guarded.requestCode(form.email))
        assertEquals(RecoveryResult.ServerError, guarded.resetPassword(form))
        val logs = ShadowLog.getLogs().joinToString { it.msg }
        assertTrue(logs.contains("IllegalStateException"))
        assertFalse(logs.contains("123456"))
        assertFalse(logs.contains("Password25"))
        val dto = PasswordResetRequestDto(form.email, form.code, form.password)
        assertFalse(dto.toString().contains("123456"))
        assertFalse(form.toString().contains("Password25"))
        failure = CancellationException("cancelled")
        try {
            guarded.resetPassword(form)
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {
            // Expected: closing the screen cancels its request.
        }
    }
}
