package ca.cstjean.pokeledger.data

import ca.cstjean.pokeledger.data.auth.remote.BearerInterceptor
import ca.cstjean.pokeledger.data.auth.remote.SessionCallFactory
import java.io.IOException
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SessionCallFactoryTest {
    @Test
    fun aQueuedCallKeepsItsOriginalSession() {
        MockWebServer().use { server ->
            server.start()
            var token: String? = "account-a"
            val client = OkHttpClient.Builder().addInterceptor(BearerInterceptor { token }).build()
            val factory = SessionCallFactory(client) { token }
            val call = factory.newCall(Request.Builder().url(server.url("/")).build())
            token = "account-b"
            server.enqueue(MockResponse.Builder().code(200).build())
            call.execute().close()
            assertEquals("Bearer account-a", server.takeRequest().headers["Authorization"])
        }
    }

    @Test
    fun anAnonymousQueuedCallDoesNotAcquireANewSession() {
        MockWebServer().use { server ->
            server.start()
            var token: String? = null
            val client = OkHttpClient.Builder().addInterceptor(BearerInterceptor { token }).build()
            val factory = SessionCallFactory(client) { token }
            val call = factory.newCall(Request.Builder().url(server.url("/")).build())
            token = "account-b"
            server.enqueue(MockResponse.Builder().code(401).build())
            call.execute().close()
            assertNull(server.takeRequest().headers["Authorization"])
        }
    }

    @Test
    fun aGetRecoversFromAClosedPooledConnection() {
        MockWebServer().use { server ->
            server.start()
            val factory =
                SessionCallFactory(OkHttpClient.Builder().retryOnConnectionFailure(false).build()) {
                    "a"
                }
            server.enqueue(MockResponse.Builder().body("warm").build())
            factory.newCall(Request.Builder().url(server.url("/warm")).build()).execute().use {
                it.body.string()
            }
            server.enqueue(
                MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()
            )
            server.enqueue(MockResponse.Builder().body("recovered").build())
            factory.newCall(Request.Builder().url(server.url("/read")).build()).execute().use {
                assertEquals("recovered", it.body.string())
            }
            assertEquals(3, server.requestCount)
        }
    }

    @Test
    fun anAdditionIsNeverReplayedAfterItsResponseIsLost() {
        MockWebServer().use { server ->
            server.start()
            val factory =
                SessionCallFactory(OkHttpClient.Builder().retryOnConnectionFailure(false).build()) {
                    "a"
                }
            server.enqueue(MockResponse.Builder().body("warm").build())
            factory.newCall(Request.Builder().url(server.url("/warm")).build()).execute().use {
                it.body.string()
            }
            server.enqueue(
                MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()
            )
            server.enqueue(MockResponse.Builder().body("must not be consumed").build())
            val request = Request.Builder().url(
                server.url("/add")
            ).post("quantity=1".toRequestBody()).build()
            assertThrows(IOException::class.java) { factory.newCall(request).execute().close() }
            assertEquals(2, server.requestCount)
        }
    }
}
