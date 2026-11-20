package ca.cstjean.pokeledger.data.profile

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.profile.remote.ProfileApi
import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileSaveResult
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.profile.PublicProfileResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.create

/** The HTTP contract of the profile (docs/api/profile-contract.md), on Core. */
class ProfileRepositoryImplTest {
    private val http = CoreHttpTestSupport()

    @Before
    fun setUp() = http.start()

    @After
    fun tearDown() = http.close()

    private fun repository() =
        ProfileRepositoryImpl(http.retrofit().create<ProfileApi>(), ApiCaller(http.json))

    @Test
    fun coreRelativeAvatarsAreResolvedUnderTheBaseUrlOfCore() = runTest {
        val path = "profiles/avatars/0b7e7c1e-4f7a-4d2b-9a43-1f0f4c2b8a10"
        val expected = BuildConfig.CORE_BASE_URL.toHttpUrl().resolve(path).toString()
        assertEquals(BuildConfig.CORE_BASE_URL.removeSuffix("/") + "/" + path, expected)
        http.enqueue(
            200,
            """{"id":"p1","username":"Ash","visibility":"public","contactMessage":null,""" +
                """"revision":1,"displayName":"Sacha","avatarUrl":"$path"}"""
        )
        val own = (repository().load() as ProfileLoadResult.Success).profile
        assertEquals(expected, own.avatarUrl)
        http.enqueue(
            200,
            """{"id":"p2","username":"Misty","visibility":"public","avatarUrl":"$path"}"""
        )
        val other = (repository().profile("p2") as PublicProfileResult.Success).profile
        assertEquals(expected, other.avatarUrl)
    }

    @Test
    fun publicProfileAndSaveDistinguishSessionExpiryFromServerErrors() = runTest {
        for ((status, result) in listOf(
            401 to PublicProfileResult.SessionExpired,
            503 to PublicProfileResult.ServerError
        )) {
            http.enqueueError(status, "ERROR")
            assertEquals(result, repository().profile("p2"))
        }
        val draft = ProfileDraft(ProfileVisibility.PRIVATE, "message")
        for ((status, result) in listOf(
            401 to ProfileSaveResult.SessionExpired,
            503 to ProfileSaveResult.ServerError
        )) {
            http.enqueueError(status, "ERROR")
            assertEquals(result, repository().save(draft, 1))
        }
        http.enqueue(200, """{"id":"p2","username":"Misty","visibility":"unknown"}""")
        assertEquals(PublicProfileResult.ServerError, repository().profile("p2"))
        http.enqueue(200, """{"id":"p1","username":"Ash","visibility":"unknown","revision":1}""")
        assertEquals(ProfileSaveResult.ServerError, repository().save(draft, 1))
    }

    @Test
    fun getMe_readsTheOwnProfile() = runTest {
        http.enqueue(
            200,
            """{"id":"p1","username":"Ash","visibility":"private","contactMessage":null,"revision":3}"""
        )

        assertEquals(
            ProfileLoadResult.Success(OwnProfile("p1", "Ash", ProfileVisibility.PRIVATE, null, 3)),
            repository().load()
        )
        val request = http.server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/profiles/me", request.url.encodedPath)
    }

    @Test
    fun patchMe_sendsBothFieldsWithTheRevision_andAnEmptyMessageAsNull() = runTest {
        http.enqueue(
            200,
            """{"id":"p1","username":"Ash","visibility":"public","contactMessage":null,"revision":4}"""
        )

        assertEquals(
            ProfileSaveResult.Success(OwnProfile("p1", "Ash", ProfileVisibility.PUBLIC, null, 4)),
            repository().save(ProfileDraft(ProfileVisibility.PUBLIC, ""), expectedRevision = 3)
        )
        val request = http.server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/profiles/me", request.url.encodedPath)
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals(setOf("visibility", "contactMessage", "expectedRevision"), body.keys)
        assertEquals("public", body.getValue("visibility").jsonPrimitive.content)
        assertEquals(JsonNull, body.getValue("contactMessage"))
        assertEquals("3", body.getValue("expectedRevision").jsonPrimitive.content)
    }

    @Test
    fun aStaleRevisionIsAConflict_andAValidationErrorARefusal() = runTest {
        http.enqueueError(409, "REVISION_CONFLICT")
        http.enqueueError(400, "VALIDATION_FAILED", "contactMessage" to "TOO_LONG")
        val draft = ProfileDraft(ProfileVisibility.PRIVATE, "Discord")

        assertEquals(ProfileSaveResult.Conflict, repository().save(draft, 1))
        assertEquals(ProfileSaveResult.Rejected, repository().save(draft, 1))
    }

    @Test
    fun anUnknownVisibilityIsAServerError_notAGuess() = runTest {
        http.enqueue(
            200,
            """{"id":"p1","username":"Ash","visibility":"friends","contactMessage":null,"revision":0}"""
        )

        assertEquals(ProfileLoadResult.ServerError, repository().load())
    }

    @Test
    fun anotherProfile_isReadWithoutContact_or404() = runTest {
        http.enqueue(
            200,
            """{"id":"p2","username":"Misty","visibility":"public","contactMessage":"x"}"""
        )
        http.enqueueError(404, "PROFILE_NOT_FOUND")

        assertEquals(
            PublicProfileResult.Success(PublicProfile("p2", "Misty", ProfileVisibility.PUBLIC)),
            repository().profile("p2")
        )
        assertEquals("/profiles/p2", http.server.takeRequest().url.encodedPath)
        assertEquals(PublicProfileResult.NotFound, repository().profile("p3"))
    }

    @Test
    fun anExpiredSessionIsDistinctFromOtherServerErrors() = runTest {
        http.enqueueError(401, "UNAUTHORIZED")
        http.enqueueError(503, "UNAVAILABLE")

        assertEquals(ProfileLoadResult.SessionExpired, repository().load())
        assertEquals(ProfileLoadResult.ServerError, repository().load())
    }
}
