package ca.cstjean.pokeledger.data.auth

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.remote.AuthApi
import ca.cstjean.pokeledger.data.auth.remote.LoginRequestDto
import ca.cstjean.pokeledger.data.auth.remote.LoginResponseDto
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.auth.DeleteAccountResult
import ca.cstjean.pokeledger.domain.auth.LoginForm
import ca.cstjean.pokeledger.domain.auth.LoginResult
import ca.cstjean.pokeledger.domain.auth.RefreshResult
import ca.cstjean.pokeledger.domain.auth.Session
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.auth.UserRole
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.test.runTest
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

/** Sign-in, renewal and sign-out over real HTTP, with the payloads of docs/api/auth.md. */
@RunWith(AndroidJUnit4::class)
class AuthSessionRepositoryTest {
    private val server = MockWebServer()
    private val json = NetworkModule.json()
    private val form = LoginForm(identifier = " Ash@Example.com ", password = " pass word ")
    private val loginBody = """
        {"token":"Zk3b9c1Q","expiresAt":"2027-01-30T12:00:00.000Z",
         "user":{"id":"3f6c","username":"Ash_Ketchum","role":"user","extra":1},"more":true}
    """.trimIndent()

    @Before
    fun setUp() {
        server.start()
        ShadowLog.clear()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun api(): AuthApi = Retrofit.Builder()
        .baseUrl(server.url("/"))
        .client(OkHttpClient())
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create()

    private fun repository(api: AuthApi = api()) = AuthRepositoryImpl(api, json)

    private fun enqueue(code: Int, body: String = "") {
        server.enqueue(
            MockResponse.Builder()
                .code(code)
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build()
        )
    }

    @Test
    fun deleteAccount_sendsThePasswordWithTheSession() = runTest {
        enqueue(204)

        assertEquals(DeleteAccountResult.Deleted, repository().deleteAccount("tok", "secret"))

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/auth/account", request.url.encodedPath)
        assertEquals("Bearer tok", request.headers["Authorization"])
        assertEquals("""{"password":"secret"}""", request.body!!.utf8())
    }

    @Test
    fun deleteAccount_tellsAWrongPasswordFromALostSession() = runTest {
        enqueue(401, """{"statusCode":401,"code":"INVALID_CREDENTIALS","message":"x"}""")
        assertEquals(DeleteAccountResult.WrongPassword, repository().deleteAccount("tok", "bad"))
        enqueue(401, """{"statusCode":401,"code":"UNAUTHORIZED","message":"x"}""")
        assertEquals(DeleteAccountResult.SessionLost, repository().deleteAccount("tok", "pw"))
        enqueue(429, """{"statusCode":429,"code":"TOO_MANY_REQUESTS","message":"x"}""")
        assertEquals(DeleteAccountResult.TooManyRequests, repository().deleteAccount("tok", "pw"))
        enqueue(500, "")
        assertEquals(DeleteAccountResult.ServerError, repository().deleteAccount("tok", "pw"))
    }

    @Test
    fun login_success_returnsTheSession_andSendsTheFormAsTyped() = runTest {
        enqueue(200, loginBody)

        val result = repository().login(form)

        assertEquals(
            LoginResult.Success(
                Session(
                    "Zk3b9c1Q",
                    "2027-01-30T12:00:00.000Z",
                    SessionUser("3f6c", "Ash_Ketchum", UserRole.USER)
                )
            ),
            result
        )
        val request = server.takeRequest()
        assertEquals("/auth/login", request.url.encodedPath)
        val sent = json.parseToJsonElement(request.body!!.utf8()).jsonObject
        // The identifier is trimmed, the password is sent exactly as typed.
        assertEquals("Ash@Example.com", sent.getValue("identifier").jsonPrimitive.content)
        assertEquals(" pass word ", sent.getValue("password").jsonPrimitive.content)
    }

    @Test
    fun login_adminRole_isRecognized_andAnUnknownRoleIsAUser() = runTest {
        enqueue(200, loginBody.replace("\"user\",\"extra\"", "\"admin\",\"extra\""))
        enqueue(200, loginBody.replace("\"role\":\"user\"", "\"role\":\"wizard\""))

        val admin = repository().login(form) as LoginResult.Success
        val unknown = repository().login(form) as LoginResult.Success

        assertEquals(UserRole.ADMIN, admin.session.user.role)
        assertEquals(UserRole.USER, unknown.session.user.role)
    }

    @Test
    fun login_401_isRefusedCredentials_notALostSession() = runTest {
        enqueue(
            401,
            """{"statusCode":401,"code":"INVALID_CREDENTIALS","message":"Invalid credentials."}"""
        )

        assertEquals(LoginResult.InvalidCredentials, repository().login(form))
    }

    @Test
    fun login_429_isTooManyRequests() = runTest {
        enqueue(429, """{"statusCode":429,"code":"TOO_MANY_REQUESTS","message":"Too many."}""")

        assertEquals(LoginResult.TooManyRequests, repository().login(form))
    }

    @Test
    fun login_unexpectedStatuses_areServerErrors() = runTest {
        enqueue(500, """{"statusCode":500,"code":"INTERNAL_ERROR","message":"Oops."}""")
        enqueue(400, """{"statusCode":400,"code":"VALIDATION_FAILED","message":"Bad."}""")
        enqueue(502)

        repeat(3) { assertEquals(LoginResult.ServerError, repository().login(form)) }
    }

    @Test
    fun login_emptyOrUnreadableSuccess_isAServerError() = runTest {
        enqueue(200, "")
        enqueue(200, """{"token":"x"}""")
        enqueue(200, "<html>proxy</html>")

        repeat(3) { assertEquals(LoginResult.ServerError, repository().login(form)) }
    }

    @Test
    fun login_withoutNetwork_isANetworkError() = runTest {
        server.close()

        assertEquals(LoginResult.NetworkError, repository().login(form))
    }

    @Test
    fun login_unexpectedFailure_isAServerError_andLogsOnlyItsType() = runTest {
        val failing = object : AuthApi by api() {
            override suspend fun login(body: LoginRequestDto): Response<LoginResponseDto> =
                error("password ${body.password}")
        }

        assertEquals(LoginResult.ServerError, repository(failing).login(form))

        val log = ShadowLog.getLogsForTag("AuthRepository").single().msg
        assertEquals("Unexpected sign-in failure: java.lang.IllegalStateException", log)
    }

    @Test
    fun login_cancellation_isNotSwallowed() = runTest {
        val cancelled = object : AuthApi by api() {
            override suspend fun login(body: LoginRequestDto): Response<LoginResponseDto> =
                throw CancellationException("cancelled")
        }

        val failure = runCatching { repository(cancelled).login(form) }.exceptionOrNull()

        assertTrue(failure is CancellationException)
    }

    @Test
    fun refresh_200_returnsTheNewExpiry_andNamesItsSession() = runTest {
        enqueue(200, """{"expiresAt":"2027-02-02T09:30:00.000Z"}""")

        val result = repository().refresh("Zk3b9c1Q")

        assertEquals(RefreshResult.Renewed("2027-02-02T09:30:00.000Z"), result)
        val request = server.takeRequest()
        assertEquals("/auth/refresh", request.url.encodedPath)
        assertEquals("POST", request.method)
        assertEquals("Bearer Zk3b9c1Q", request.headers["Authorization"])
        assertEquals(0, request.body?.size ?: 0)
    }

    @Test
    fun refresh_401_isALostSession() = runTest {
        enqueue(401, """{"statusCode":401,"code":"UNAUTHORIZED","message":"No."}""")

        assertEquals(RefreshResult.SessionLost, repository().refresh("old"))
    }

    @Test
    fun refresh_otherFailures_keepTheSession() = runTest {
        enqueue(500, """{"statusCode":500,"code":"INTERNAL_ERROR","message":"Oops."}""")
        enqueue(200, "")
        enqueue(200, "garbage")

        repeat(3) { assertEquals(RefreshResult.Unavailable, repository().refresh("t")) }
        server.close()
        assertEquals(RefreshResult.Unavailable, repository().refresh("t"))
    }

    @Test
    fun logout_sendsTheTokenOfTheSessionToClose() = runTest {
        enqueue(204)

        repository().logout("Zk3b9c1Q")

        val request = server.takeRequest()
        assertEquals("/auth/logout", request.url.encodedPath)
        assertEquals("Bearer Zk3b9c1Q", request.headers["Authorization"])
    }

    @Test
    fun logout_neverFails() = runTest {
        enqueue(401, """{"statusCode":401,"code":"UNAUTHORIZED","message":"No."}""")
        repository().logout("t")
        enqueue(500)
        repository().logout("t")
        server.close()

        repository().logout("t")

        assertNull(ShadowLog.getLogsForTag("AuthRepository").firstOrNull())
    }
}
