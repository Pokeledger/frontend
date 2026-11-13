package ca.cstjean.pokeledger.data.catalog

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CardResult
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.catalog.SetsResult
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
        assertEquals("eevee", request.url.queryParameter("name"))
        assertEquals("1", request.url.queryParameter("page"))
        assertEquals("10", request.url.queryParameter("pageSize"))
        assertEquals(setOf("name", "page", "pageSize"), request.url.queryParameterNames)
        val card = page.items.single()
        assertEquals("c1", card.id)
        assertEquals("133/165", card.collectorNumber)
        assertEquals("sv3pt5", card.setId)
        assertEquals(listOf(133), card.pokedexNumbers)
        assertEquals("https://img.test/c1.png", card.imageUrl)
        assertEquals(CardCategory.POKEMON, card.category)
        assertEquals(listOf(Finish.NORMAL, Finish.HOLO), card.availableFinishes)
        assertTrue(page.hasMore)
    }

    @Test
    fun browse_sendsEveryCriterionUnderTheNamesOfCore() = runTest {
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")
        http.enqueue(200, """{"items":[],"page":2,"pageSize":10,"total":0}""")
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")

        repository.browse(
            CardQuery(
                text = "x",
                setId = "sv3pt5",
                rarity = "Rare",
                finish = Finish.REVERSE,
                category = CardCategory.TRAINER
            ),
            1
        )
        repository.browse(CardQuery(text = " 0133 ", field = SearchField.POKEDEX_NUMBER), 2)
        repository.browse(CardQuery(text = "133/165", field = SearchField.COLLECTOR_NUMBER), 1)

        val first = http.server.takeRequest().url
        assertEquals("x", first.queryParameter("name"))
        assertEquals("sv3pt5", first.queryParameter("setId"))
        assertEquals("Rare", first.queryParameter("rarity"))
        assertEquals("reverse", first.queryParameter("finish"))
        assertEquals("Trainer", first.queryParameter("supertype"))
        val pokedex = http.server.takeRequest().url
        assertEquals("133", pokedex.queryParameter("nationalPokedexNumber"))
        assertNull(pokedex.queryParameter("name"))
        assertEquals("2", pokedex.queryParameter("page"))
        assertEquals("133/165", http.server.takeRequest().url.queryParameter("number"))
    }

    @Test
    fun card_readsOneCard_andAnUnknownOneIsNotFound() = runTest {
        http.enqueue(200, CoreHttpTestSupport.CARD)
        http.enqueueError(404, "CARD_NOT_FOUND")
        http.enqueueError(400, "VALIDATION_FAILED")
        http.enqueue(500, "{}")

        assertEquals("Eevee", (repository.card("sv3pt5-133") as CardResult.Success).card.name)
        assertEquals("/catalog/cards/sv3pt5-133", http.server.takeRequest().url.encodedPath)
        assertEquals(CardResult.NotFound, repository.card("x"))
        assertEquals(CardResult.Failed(RequestFailure.SERVER), repository.card("x"))
        assertEquals(CardResult.Failed(RequestFailure.SERVER), repository.card("x"))
    }

    @Test
    fun sets_listsTheExtensions_withTheirSupport() = runTest {
        http.enqueue(
            200,
            """{"items":[{"id":"sv3pt5","name":"151","printedTotal":165},""" +
                """{"id":"old","name":"Old","supported":false}]}"""
        )
        http.enqueueError(404, "NOT_FOUND")
        http.enqueue(500, "{}")

        val sets = (repository.sets() as SetsResult.Success).sets

        assertEquals(listOf(CardSet("sv3pt5", "151"), CardSet("old", "Old", false)), sets)
        assertEquals("/sets", http.server.takeRequest().url.encodedPath)
        assertEquals(SetsResult.Failed(RequestFailure.SERVER), repository.sets())
        assertEquals(SetsResult.Failed(RequestFailure.SERVER), repository.sets())
    }

    @Test
    fun aNumberAlreadyWithItsTotal_isKeptAsPrinted() = runTest {
        http.enqueue(
            200,
            """{"items":[{"id":"l","name":"Mine","number":"12/99","printedTotal":165,""" +
                """"supertype":"energy"}],"page":1,"pageSize":10,"total":1}"""
        )

        val card = (repository.search("", 1) as SearchResult.Success).cards.items.single()

        assertEquals("12/99", card.collectorNumber)
        assertEquals(CardCategory.ENERGY, card.category)
    }

    @Test
    fun aCardWithoutFinishes_offersTheThree() = runTest {
        http.enqueue(
            200,
            """{"items":[{"id":"c2","name":"Odd","supertype":"mystery",""" +
                """"availableFinishes":["promo"]}],""" +
                """"page":1,"pageSize":10,"total":1}"""
        )

        val card = (repository.search("", 1) as SearchResult.Success).cards.items.single()

        assertEquals(Finish.entries, card.availableFinishes)
        assertEquals(CardCategory.UNKNOWN, card.category)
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
    fun verify_sendsTheCriteria_andAFoundCardIsReadAgain() = runTest {
        http.enqueue(201, """{"status":"absent"}""")
        val draft = LocalCardDraft(
            name = " Pikachu des Alpes ",
            collectorNumber = " 25 ",
            verificationSetId = "sv3pt5"
        )

        assertEquals(VerifyResult.Absent, repository.verify(draft))
        val sent = Json.parseToJsonElement(http.server.takeRequest().body!!.utf8()).jsonObject
        assertEquals("card", sent.getValue("type").jsonPrimitive.content)
        val criteria = sent.getValue("criteria").jsonObject
        assertEquals("Pikachu des Alpes", criteria.getValue("name").jsonPrimitive.content)
        assertEquals("25", criteria.getValue("number").jsonPrimitive.content)
        assertEquals("sv3pt5", criteria.getValue("setId").jsonPrimitive.content)

        http.enqueue(201, """{"status":"found","id":"c1"}""")
        http.enqueue(200, CoreHttpTestSupport.CARD)
        val found = repository.verify(draft) as VerifyResult.Found
        assertEquals("c1", found.cards.single().id)
        http.enqueue(201, """{"status":"found"}""")
        assertEquals(VerifyResult.Failed(RequestFailure.SERVER), repository.verify(draft))
    }

    @Test
    fun verify_unavailable_isNeverAbsent() = runTest {
        http.enqueue(201, """{"status":"unavailable"}""")

        assertEquals(VerifyResult.Unavailable, repository.verify(LocalCardDraft(name = "X")))
    }

    @Test
    fun verify_anUnknownVerdict_isAServerProblem() = runTest {
        http.enqueue(201, """{"status":"maybe"}""")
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
        http.enqueueError(400, "VALIDATION_FAILED", "number" to "TOO_LONG")

        val result = repository.verify(
            LocalCardDraft(name = "X", collectorNumber = " 12/99 ", verificationSetId = "sv3pt5")
        )

        assertEquals(
            VerifyResult.Rejected(
                mapOf(LocalCardField.COLLECTOR_NUMBER to LocalCardError.TOO_LONG)
            ),
            result
        )
        val sent = Json.parseToJsonElement(http.server.takeRequest().body!!.utf8()).jsonObject
        assertEquals(
            "12/99",
            sent.getValue("criteria").jsonObject.getValue("number").jsonPrimitive.content
        )
    }
}
