package ca.cstjean.pokeledger.data.profile

import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.profile.remote.SocialApi
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.profile.SocialResult
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.create

class SocialRepositoryImplTest {
    private val http = CoreHttpTestSupport()

    @Before fun before() = http.start()

    @After fun after() = http.close()
    private fun repo() =
        SocialRepositoryImpl(http.retrofit().create<SocialApi>(), ApiCaller(http.json))

    @Test
    fun searchUsesUsernameQuery_andMapsAccessAndDisplayName() = runTest {
        http.enqueue(
            200,
            """
            {
              "items": [
                {
                  "profile": {
                    "id": "p",
                    "username": "Misty",
                    "displayName": "Ondine",
                    "visibility": "private",
                    "avatarUrl": null
                  },
                  "canView": false,
                  "relationship": "outgoing"
                }
              ],
              "page": 2,
              "pageSize": 30,
              "total": 31
            }
            """.trimIndent()
        )
        val result = repo().search("ist", 2) as SocialResult.Success
        assertEquals("Ondine", result.value.items.single().profile.displayName)
        assertEquals(false, result.value.items.single().canView)
        val request = http.server.takeRequest()
        assertEquals(
            "/profiles?username=ist&page=2&pageSize=30",
            request.url.encodedPath + "?" + request.url.encodedQuery
        )
    }

    @Test
    fun binderEndpointsReturnOnlySharedData() = runTest {
        http.enqueue(
            200,
            """
            {
              "items": [
                {
                  "id": "b",
                  "name": "Favorites",
                  "cardCount": 1,
                  "color": null
                }
              ],
              "page": 1,
              "pageSize": 30,
              "total": 1
            }
            """.trimIndent()
        )
        assertEquals("b", (repo().binders("p", 1) as SocialResult.Success).value.items.single().id)
        assertEquals("/profiles/p/binders", http.server.takeRequest().url.encodedPath)
        http.enqueue(
            200,
            """{"id":"b","name":"Favorites","items":[{"id":"e","position":1,"card":""" +
                CoreHttpTestSupport.CARD +
                ""","finish":"holo","photoUrl":"https://photos.test/e.jpg"}],"page":1,"pageSize":30,"total":1}"""
        )
        val entry = (repo().binder("p", "b", 1) as SocialResult.Success).value.items.single()
        assertEquals("https://photos.test/e.jpg", entry.photoUrl)
        assertEquals("Eevee", entry.card.name)
        assertEquals("/profiles/p/binders/b", http.server.takeRequest().url.encodedPath)
    }

    @Test
    fun avatarUsesMultipartRevision_andDeleteUsesTheCurrentRevision() = runTest {
        val body = """
            {
              "id": "p",
              "username": "Ash",
              "visibility": "private",
              "contactMessage": null,
              "revision": 2,
              "displayName": "Ash",
              "avatarUrl": null
            }
        """.trimIndent()
        http.enqueue(200, body)
        assertTrue(
            repo().avatar(PhotoUpload(byteArrayOf(1), "image/jpeg"), 1) is SocialResult.Success
        )
        val upload = http.server.takeRequest()
        assertEquals("PUT", upload.method)
        assertEquals("/profiles/me/avatar", upload.url.encodedPath)
        assertTrue(upload.body!!.utf8().contains("expectedRevision"))
        http.enqueue(200, body)
        assertTrue(repo().avatar(null, 2) is SocialResult.Success)
        val removal = http.server.takeRequest()
        assertEquals("DELETE", removal.method)
        assertEquals("2", removal.url.queryParameter("expectedRevision"))
    }

    @Test
    fun forbiddenAndMalformedResponsesNeverExposeAProfile() = runTest {
        http.enqueueError(404, "PROFILE_NOT_FOUND")
        assertEquals(SocialResult.Failure(true), repo().binders("p", 1))
        http.enqueueError(503, "INTERNAL_ERROR")
        assertEquals(SocialResult.Failure(), repo().search("x", 1))
        http.enqueueError(401, "UNAUTHORIZED")
        assertEquals(
            SocialResult.Failure(failure = RequestFailure.SESSION_EXPIRED),
            repo().search("x", 1)
        )
        http.enqueue(
            200,
            """
            {
              "items": [
                {
                  "profile": {
                    "id": "p",
                    "username": "Misty",
                    "visibility": "unknown"
                  },
                  "canView": true,
                  "relationship": "none"
                }
              ],
              "page": 1,
              "pageSize": 30,
              "total": 1
            }
            """.trimIndent()
        )
        assertEquals(SocialResult.Failure(), repo().search("x", 1))
    }
}
