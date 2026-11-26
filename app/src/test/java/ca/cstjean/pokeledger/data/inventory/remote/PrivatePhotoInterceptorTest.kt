package ca.cstjean.pokeledger.data.inventory.remote

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Which image requests carry the session, on the wire. */
class PrivatePhotoInterceptorTest {
    private val core = MockWebServer()
    private val other = MockWebServer()
    private var session: String? = SESSION
    private lateinit var base: HttpUrl
    private lateinit var client: OkHttpClient
    private lateinit var interceptor: PrivatePhotoInterceptor

    @Before
    fun setUp() {
        core.start()
        other.start()
        base = core.url("/core/")
        interceptor = PrivatePhotoInterceptor(base.toString()) { session }
        client = OkHttpClient.Builder().addInterceptor(interceptor).build()
    }

    @After
    fun tearDown() {
        core.close()
        other.close()
    }

    /** The Authorization header the server received for [url] (answered with [status]). */
    private fun authorizationFor(
        url: HttpUrl,
        server: MockWebServer = core,
        status: Int = 200,
        post: Boolean = false
    ): String? {
        server.enqueue(MockResponse.Builder().code(status).build())
        val request = Request.Builder().url(url).apply {
            if (post) post("{}".toRequestBody("application/json".toMediaType()))
        }.build()
        client.newCall(request).execute().close()
        return server.takeRequest().headers["Authorization"]
    }

    @Test
    fun theSessionGoesToTheAvatarAndPhotoRoutesOfCore() {
        val avatar = base.resolve("profiles/avatars/0b7e7c1e-4f7a-4d2b-9a43-1f0f4c2b8a10")!!
        assertEquals("Bearer $SESSION", authorizationFor(avatar))
        val photo = base.resolve("collection/items/i1/photo")!!
        assertEquals("Bearer $SESSION", authorizationFor(photo))
        // A refused avatar (401, 404) is only an answer: the image loader shows the initial.
        assertEquals("Bearer $SESSION", authorizationFor(avatar, status = 401))
        assertEquals("Bearer $SESSION", authorizationFor(avatar, status = 404))
    }

    @Test
    fun theSessionNeverGoesElsewhere() {
        val otherHost = other.url("/core/profiles/avatars/a1")
        assertNull(authorizationFor(otherHost, server = other))
        listOf(
            "profiles/me",
            "profiles/avatars/a1/extra",
            "profiles/avatars/",
            "collection/items/i1",
            "cards/c1/image"
        ).forEach { assertNull(it, authorizationFor(base.resolve(it)!!)) }
        // Same host and port, outside the base path of Core.
        assertNull(authorizationFor(core.url("/profiles/avatars/a1")))
        assertNull(authorizationFor(base.resolve("profiles/avatars/a1")!!, post = true))
        session = null
        assertNull(authorizationFor(base.resolve("profiles/avatars/a1")!!))
    }

    @Test
    fun onlyTheCopyPhotoIsAcceptedAsThePhotoOfACopy() {
        val photo = base.resolve("collection/items/i1/photo").toString()
        assertTrue(interceptor.isAcceptedPhoto(photo))
        assertTrue(interceptor.isAcceptedPhoto("https://images.example/card.png"))
        assertFalse(interceptor.isAcceptedPhoto(base.resolve("profiles/avatars/a1").toString()))
        assertFalse(
            PrivatePhotoInterceptor("not a url") { SESSION }
                .carriesSession(base.resolve("profiles/avatars/a1")!!)
        )
    }

    @Test
    fun relativeCorePhotoPathsAreResolvedOnTheCoreOfThisApp() {
        // Core v0.3.1: a copy's photo is a path relative to Core, query kept.
        val own = interceptor.onCore("collection/items/12/photo?v=1763553600000")
        assertEquals(base.resolve("collection/items/12/photo?v=1763553600000").toString(), own)
        assertTrue(interceptor.isAcceptedPhoto(own))
        // An absolute URL on another host is no longer moved onto Core: it stays off the session.
        val elsewhere = "http://core.internal:3000/collection/items/12/photo?v=1763553600000"
        assertEquals(elsewhere, interceptor.onCore(elsewhere))
        assertFalse(interceptor.isAcceptedPhoto(elsewhere))
        // A photo in a friend's binder is a path relative to Core.
        val path = "profiles/p1/binders/7/entries/3/photo"
        val shared = interceptor.onCore(path)
        assertEquals(base.resolve(path).toString(), shared)
        assertTrue(interceptor.isAcceptedPhoto(shared))
        assertEquals("Bearer $SESSION", authorizationFor(base.resolve(path)!!))
        // Anything else is left as it is, so the session never follows it.
        val cardImage = "https://images.example/card.png"
        assertEquals(cardImage, interceptor.onCore(cardImage))
        assertEquals("http://evil.test/other", interceptor.onCore("http://evil.test/other"))
        assertFalse(interceptor.isAcceptedPhoto(interceptor.onCore("http://evil.test/other")))
    }

    private companion object {
        const val SESSION = "session-token"
    }
}
