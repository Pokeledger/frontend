package ca.cstjean.pokeledger.data.catalog

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.catalog.VerifyResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.create

/** Real HTTP calls against a local server returning the payloads of docs/api/inventory.md. */
// Robolectric records android.util.Log, used when the HTTP stack fails unexpectedly.
@RunWith(AndroidJUnit4::class)
class CatalogRepositoryImplTest {
    private val http = CoreHttpTestSupport()
    private val repository get() = CatalogRepositoryImpl(
        http.retrofit().create<CatalogApi>(),
        ApiCaller(http.json)
    )

    @Before
    fun setUp() = http.start()

    @After
    fun tearDown() = http.close()

    @Test
    fun search_sendsTheQueryAndMapsTheCards() = runTest {
        http.enqueue(
            200,
            """{"items":[${CoreHttpTestSupport.CARD}],"page":1,"pageSize":10,"total":11}"""
        )

        val page = (repository.search(" eevee ", 1) as SearchResult.Success).cards

        val request = http.server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/catalog/cards", request.url.encodedPath)
        assertEquals("eevee", request.url.queryParameter("query"))
        assertEquals("1", request.url.queryParameter("page"))
        assertEquals("10", request.url.queryParameter("pageSize"))
        val card = page.items.single()
        assertEquals("c1", card.id)
        assertEquals(CardCategory.POKEMON, card.category)
        assertEquals(listOf(Finish.NORMAL, Finish.HOLO), card.availableFinishes)
        assertTrue(page.hasMore)
    }

    @Test
    fun aCardWithoutFinishes_offersTheThree() = runTest {
        http.enqueue(
            200,
            """{"items":[{"id":"c2","name":"Odd","category":"mystery",""" +
                """"availableFinishes":["promo"]}],""" +
                """"page":1,"pageSize":10,"total":1}"""
        )

        val card = (repository.search("", 1) as SearchResult.Success).cards.items.single()

        assertEquals(Finish.entries, card.availableFinishes)
        assertEquals(CardCategory.POKEMON, card.category)
        assertNull(card.collectorNumber)
        assertFalse(card.isLocal)
    }

    @Test
    fun searchFailures_areSorted() = runTest {
        fun failure(result: SearchResult) = (result as SearchResult.Failed).failure

        http.enqueue(401, """{"statusCode":401,"code":"UNAUTHORIZED"}""")
        assertEquals(RequestFailure.SESSION_EXPIRED, failure(repository.search("", 1)))
        http.enqueue(429, """{"statusCode":429,"code":"TOO_MANY_REQUESTS"}""")
        assertEquals(RequestFailure.TOO_MANY_REQUESTS, failure(repository.search("", 1)))
        http.enqueue(500, """{"statusCode":500,"code":"INTERNAL_ERROR"}""")
        assertEquals(RequestFailure.SERVER, failure(repository.search("", 1)))
        http.enqueueError(400, "VALIDATION_FAILED", "query" to "TOO_LONG")
        assertEquals(RequestFailure.SERVER, failure(repository.search("", 1)))
        http.enqueue(200, "not json")
        assertEquals(RequestFailure.SERVER, failure(repository.search("", 1)))
    }

    @Test
    fun anUnreachableServer_isANetworkFailure() = runTest {
        val repository = repository
        http.close()

        assertEquals(
            SearchResult.Failed(RequestFailure.NETWORK),
            repository.search("", 1)
        )
    }

    @Test
    fun verify_sendsTheDraftWithoutBlankOptionalFields() = runTest {
        http.enqueue(200, """{"verdict":"absent","verificationId":"v1"}""")

        val result = repository.verify(
            LocalCardDraft(name = " Pikachu des Alpes ", collectorNumber = " ")
        )

        assertEquals(VerifyResult.Absent("v1"), result)
        val sent = Json.parseToJsonElement(http.server.takeRequest().body!!.utf8()).jsonObject
        assertEquals("Pikachu des Alpes", sent.getValue("name").jsonPrimitive.content)
        assertFalse("collectorNumber" in sent)
    }

    @Test
    fun verify_found_listsTheCatalogCards() = runTest {
        http.enqueue(200, """{"verdict":"found","matches":[${CoreHttpTestSupport.CARD}]}""")

        val found = repository.verify(LocalCardDraft(name = "Eevee")) as VerifyResult.Found

        assertEquals(listOf("c1"), found.cards.map { it.id })
    }

    @Test
    fun verify_unavailable_isNeverAbsent() = runTest {
        http.enqueue(200, """{"verdict":"unavailable"}""")

        assertEquals(VerifyResult.Unavailable, repository.verify(LocalCardDraft(name = "X")))
    }

    @Test
    fun verify_anAbsentVerdictWithoutAnId_orAnUnknownVerdict_isAServerProblem() = runTest {
        http.enqueue(200, """{"verdict":"absent"}""")
        assertEquals(
            VerifyResult.Failed(RequestFailure.SERVER),
            repository.verify(LocalCardDraft(name = "X"))
        )
        http.enqueue(200, """{"verdict":"maybe"}""")
        assertEquals(
            VerifyResult.Failed(RequestFailure.SERVER),
            repository.verify(LocalCardDraft(name = "X"))
        )
    }

    @Test
    fun verify_fieldErrors_areRejected() = runTest {
        http.enqueueError(
            400,
            "VALIDATION_FAILED",
            "name" to "TOO_LONG",
            "name" to "REQUIRED",
            "other" to "X"
        )

        assertEquals(
            VerifyResult.Rejected(mapOf(LocalCardField.NAME to LocalCardError.TOO_LONG)),
            repository.verify(LocalCardDraft(name = "X"))
        )
    }

    @Test
    fun verify_anUnknownErrorCode_isInvalid() = runTest {
        http.enqueueError(400, "VALIDATION_FAILED", "rarity" to "SOMETHING_NEW")

        assertEquals(
            VerifyResult.Rejected(mapOf(LocalCardField.RARITY to LocalCardError.INVALID)),
            repository.verify(LocalCardDraft(name = "X"))
        )
    }

    @Test
    fun verify_anUnreadableRefusal_isAServerProblem() = runTest {
        http.enqueue(400, "")

        assertEquals(
            VerifyResult.Failed(RequestFailure.SERVER),
            repository.verify(LocalCardDraft(name = "X"))
        )
    }

    @Test
    fun verify_sendsTheCollectorNumber_andReadsItsErrors() = runTest {
        http.enqueueError(400, "VALIDATION_FAILED", "collectorNumber" to "TOO_LONG")

        val result = repository.verify(LocalCardDraft(name = "X", collectorNumber = " 12/99 "))

        assertEquals(
            VerifyResult.Rejected(
                mapOf(LocalCardField.COLLECTOR_NUMBER to LocalCardError.TOO_LONG)
            ),
            result
        )
        val sent = Json.parseToJsonElement(http.server.takeRequest().body!!.utf8()).jsonObject
        assertEquals("12/99", sent.getValue("collectorNumber").jsonPrimitive.content)
    }
}
