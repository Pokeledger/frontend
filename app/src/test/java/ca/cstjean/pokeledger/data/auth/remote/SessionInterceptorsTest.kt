package ca.cstjean.pokeledger.data.auth.remote

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** The two interceptors of docs/api/auth.md, over real HTTP. */
class SessionInterceptorsTest {
    private val server = MockWebServer()
    private val lost = mutableListOf<String>()
    private var token: String? = "current"
    private val client = OkHttpClient.Builder()
        .addInterceptor(BearerInterceptor { token })
        .addInterceptor(SessionLostInterceptor { lost += it })
        .build()

    @Before
    fun setUp() {
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun call(path: String, authorization: String? = null) {
        server.enqueue(MockResponse.Builder().code(401).build())
        val request = Request.Builder().url(server.url(path)).post("".toRequestBody())
        authorization?.let { request.header("Authorization", it) }
        client.newCall(request.build()).execute().close()
    }

    @Test
    fun bearer_addsTheCurrentToken() {
        call("/core/cards")

        assertEquals("Bearer current", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun bearer_keepsTheTokenAnExplicitCallNamed() {
        call("/auth/refresh", authorization = "Bearer older")

        assertEquals("Bearer older", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun bearer_sendsNothingWhenSignedOut() {
        token = null

        call("/auth/login")

        assertNull(server.takeRequest().headers["Authorization"])
    }

    @Test
    fun a401_withAToken_reportsThatSession() {
        call("/core/cards")

        assertEquals(listOf("current"), lost)
    }

    @Test
    fun a401_reportsTheTokenThatWasSent_notTheCurrentOne() {
        call("/auth/refresh", authorization = "Bearer older")

        assertEquals(listOf("older"), lost)
    }

    @Test
    fun a401_onSignIn_isAFormErrorAndNeverALostSession() {
        // Even if a token were attached, the sign-in route is not a session check.
        call("/auth/login")

        assertEquals(emptyList<String>(), lost)
    }

    @Test
    fun a401_onAccountDeletion_isReadByTheScreen_notALostSession() {
        // A wrong password answers 401 INVALID_CREDENTIALS: the session must stay.
        call("/auth/account")

        assertEquals(emptyList<String>(), lost)
    }

    @Test
    fun a401_withoutAToken_reportsNothing() {
        token = null

        call("/core/cards")

        assertEquals(emptyList<String>(), lost)
    }

    @Test
    fun otherStatuses_doNotEndTheSession() {
        listOf(403, 404, 429, 500).forEach { code ->
            server.enqueue(MockResponse.Builder().code(code).build())
            client.newCall(
                Request.Builder().url(server.url("/core/cards")).build()
            ).execute().close()
        }

        assertEquals(emptyList<String>(), lost)
    }

    @Test
    fun a401_isNotRetried() {
        call("/core/cards")

        assertEquals(1, server.requestCount)
    }
}
