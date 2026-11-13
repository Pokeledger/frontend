package ca.cstjean.pokeledger.data.profile

import ca.cstjean.pokeledger.data.profile.remote.ProfileApi
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.profile.Profile
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileSaveResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

class ProfileRepositoryImplTest {
    private val server = MockWebServer()
    private val json = NetworkModule.json()

    @Before
    fun setUp() {
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun repository(): ProfileRepositoryImpl {
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create<ProfileApi>()
        return ProfileRepositoryImpl(api)
    }

    private fun enqueue(code: Int, body: String) {
        server.enqueue(
            MockResponse.Builder()
                .code(code)
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build()
        )
    }

    @Test
    fun getProfile_mapsThePrivateAndOptionalFields() = runTest {
        enqueue(
            200,
            """{"email":"ash@example.com","username":"Ash","displayName":null,"bio":null}"""
        )

        assertEquals(
            ProfileLoadResult.Success(Profile("ash@example.com", "Ash", null, null)),
            repository().load()
        )
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/auth/profile", request.url.encodedPath)
    }

    @Test
    fun putProfile_sendsOnlyEditableFieldsAndMapsTheSavedValues() = runTest {
        enqueue(
            200,
            """{"email":"ash@example.com","username":"Ash","displayName":"Ash K.","bio":"Trainer"}"""
        )

        assertEquals(
            ProfileSaveResult.Success(
                Profile("ash@example.com", "Ash", "Ash K.", "Trainer")
            ),
            repository().save(ProfileDraft("Ash K.", "Trainer"))
        )
        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/auth/profile", request.url.encodedPath)
        assertEquals(
            setOf("displayName", "bio"),
            Json.parseToJsonElement(request.body!!.utf8()).jsonObject.keys
        )
    }

    @Test
    fun aRefusedWriteDoesNotReturnSuccess() = runTest {
        enqueue(400, """{"statusCode":400,"code":"VALIDATION_FAILED"}""")

        assertEquals(
            ProfileSaveResult.Rejected,
            repository().save(ProfileDraft("Ash", ""))
        )
    }

    @Test
    fun anExpiredSessionIsDistinctFromOtherServerErrors() = runTest {
        enqueue(401, """{"statusCode":401,"code":"UNAUTHORIZED"}""")

        assertEquals(ProfileLoadResult.SessionExpired, repository().load())
    }

    @Test
    fun anUnexpectedStatusIsAServerError() = runTest {
        enqueue(503, """{"statusCode":503,"code":"UNAVAILABLE"}""")

        assertEquals(ProfileSaveResult.ServerError, repository().save(ProfileDraft("", "")))
    }
}
