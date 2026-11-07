package ca.cstjean.pokeledger.data.inventory

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.CreateCardResult
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.QuantityError
import ca.cstjean.pokeledger.domain.inventory.RemoveResult
import ca.cstjean.pokeledger.domain.inventory.ShelvesResult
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
class InventoryRepositoryImplTest {
    private val http = CoreHttpTestSupport()
    private val repository get() = InventoryRepositoryImpl(
        http.retrofit().create<InventoryApi>(),
        ApiCaller(http.json)
    )
    private val possession =
        """{"id":"p1","card":${CoreHttpTestSupport.CARD},"finish":"holo","quantity":5}"""

    @Before
    fun setUp() = http.start()

    @After
    fun tearDown() = http.close()

    private suspend fun add(): AddResult = repository.add("c1", Finish.HOLO, 2)

    @Test
    fun add_sendsTheIncrementAndReturnsTheTotal() = runTest {
        http.enqueue(201, possession)

        val result = add() as AddResult.Success

        assertEquals(5, result.possession.quantity)
        assertEquals(Finish.HOLO, result.possession.finish)
        assertEquals("Eevee", result.possession.card.name)
        val request = http.server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/collection/items", request.url.encodedPath)
        val sent = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals(setOf("cardId", "finish", "quantity"), sent.keys)
        assertEquals("holo", sent.getValue("finish").jsonPrimitive.content)
        assertEquals("2", sent.getValue("quantity").jsonPrimitive.content)
    }

    @Test
    fun add_acceptsA200WhenItAccumulated() = runTest {
        http.enqueue(200, possession)

        assertTrue(add() is AddResult.Success)
    }

    @Test
    fun add_refusals_areMappedToTheirMeaning() = runTest {
        http.enqueueError(400, "VALIDATION_FAILED", "quantity" to "NOT_INTEGER")
        assertEquals(AddResult.InvalidQuantity(QuantityError.NOT_INTEGER), add())
        http.enqueueError(400, "VALIDATION_FAILED", "quantity" to "SOMETHING_NEW")
        assertEquals(AddResult.InvalidQuantity(QuantityError.NOT_POSITIVE), add())
        http.enqueueError(400, "VALIDATION_FAILED", "finish" to "NOT_AVAILABLE")
        assertEquals(AddResult.FinishNotAvailable, add())
        http.enqueueError(400, "VALIDATION_FAILED", "cardId" to "INVALID")
        assertEquals(AddResult.CardNotFound, add())
        http.enqueueError(404, "CARD_NOT_FOUND")
        assertEquals(AddResult.CardNotFound, add())
        http.enqueueError(409, "QUANTITY_OVERFLOW")
        assertEquals(AddResult.QuantityOverflow, add())
        http.enqueueError(409, "SOMETHING_ELSE")
        assertEquals(AddResult.Failed(RequestFailure.SERVER), add())
    }

    @Test
    fun add_failures_areSorted() = runTest {
        http.enqueueError(401, "UNAUTHORIZED")
        assertEquals(AddResult.Failed(RequestFailure.SESSION_EXPIRED), add())
        http.enqueueError(429, "TOO_MANY_REQUESTS")
        assertEquals(AddResult.Failed(RequestFailure.TOO_MANY_REQUESTS), add())
        http.enqueueError(500, "INTERNAL_ERROR")
        assertEquals(AddResult.Failed(RequestFailure.SERVER), add())
        // An answer the app cannot show: unknown finish.
        http.enqueue(201, possession.replace("\"holo\",\"quantity\"", "\"promo\",\"quantity\""))
        assertEquals(AddResult.Failed(RequestFailure.SERVER), add())
    }

    @Test
    fun list_dropsAPossessionWithAnUnknownFinish() = runTest {
        val unknown = possession.replace("\"id\":\"p1\"", "\"id\":\"p2\"")
            .replace("\"finish\":\"holo\"", "\"finish\":\"promo\"")
        http.enqueue(200, """{"items":[$possession,$unknown],"page":1,"pageSize":10,"total":2}""")

        val page = (repository.list(1) as InventoryResult.Success).possessions

        assertEquals(listOf("p1"), page.items.map { it.id })
        assertFalse(page.hasMore)
        val request = http.server.takeRequest()
        assertEquals("/collection/items", request.url.encodedPath)
        assertEquals("1", request.url.queryParameter("page"))
    }

    @Test
    fun list_failures_areSorted() = runTest {
        http.enqueueError(401, "UNAUTHORIZED")
        assertEquals(InventoryResult.Failed(RequestFailure.SESSION_EXPIRED), repository.list(1))
        http.enqueueError(400, "VALIDATION_FAILED")
        assertEquals(InventoryResult.Failed(RequestFailure.SERVER), repository.list(1))
    }

    @Test
    fun createLocalCard_sendsTheDraftAndReturnsThePersonalCard() = runTest {
        http.enqueue(
            201,
            """{"id":"l1","name":"Pikachu des Alpes","supertype":"Trainer","availableFinishes":""" +
                """["normal","holo","reverse"],"isLocal":true}"""
        )
        val draft = LocalCardDraft(
            name = " Pikachu des Alpes ",
            collectorNumber = "",
            category = CardCategory.TRAINER,
            rarity = " Rare "
        )

        val card = (repository.createLocalCard(draft, "v1") as CreateCardResult.Created).card

        assertTrue(card.isLocal)
        assertEquals(CardCategory.TRAINER, card.category)
        val request = http.server.takeRequest()
        assertEquals("/collection/local-cards", request.url.encodedPath)
        val sent = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("Pikachu des Alpes", sent.getValue("name").jsonPrimitive.content)
        assertEquals("Trainer", sent.getValue("supertype").jsonPrimitive.content)
        assertEquals("Rare", sent.getValue("rarity").jsonPrimitive.content)
        assertEquals("v1", sent.getValue("verificationId").jsonPrimitive.content)
        assertFalse("collectorNumber" in sent)
    }

    @Test
    fun createLocalCard_refusals_areMapped() = runTest {
        val draft = LocalCardDraft(name = "X")

        http.enqueueError(409, "VERIFICATION_REQUIRED")
        assertEquals(CreateCardResult.VerificationRequired, repository.createLocalCard(draft, "v"))
        http.enqueueError(400, "VALIDATION_FAILED", "name" to "TOO_LONG", "name" to "REQUIRED")
        assertEquals(
            CreateCardResult.Rejected(mapOf(LocalCardField.NAME to LocalCardError.TOO_LONG)),
            repository.createLocalCard(draft, "v")
        )
        http.enqueueError(400, "VALIDATION_FAILED", "supertype" to "INVALID")
        assertEquals(
            CreateCardResult.Failed(RequestFailure.SERVER),
            repository.createLocalCard(draft, "v")
        )
        http.enqueueError(429, "TOO_MANY_REQUESTS")
        assertEquals(
            CreateCardResult.Failed(RequestFailure.TOO_MANY_REQUESTS),
            repository.createLocalCard(draft, "v")
        )
    }

    @Test
    fun changeFinish_patchesThePossession() = runTest {
        http.enqueue(200, possession.replace("\"holo\",\"quantity\"", "\"reverse\",\"quantity\""))

        val result = repository.changeFinish("p1", Finish.REVERSE) as ChangeFinishResult.Success

        assertEquals(Finish.REVERSE, result.possession.finish)
        val request = http.server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/collection/items/p1", request.url.encodedPath)
        val sent = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("reverse", sent.getValue("finish").jsonPrimitive.content)
    }

    @Test
    fun changeFinish_refusals_areMapped() = runTest {
        http.enqueueError(404, "ITEM_NOT_FOUND")
        assertEquals(ChangeFinishResult.NotFound, repository.changeFinish("p1", Finish.HOLO))
        http.enqueueError(400, "VALIDATION_FAILED", "finish" to "NOT_AVAILABLE")
        assertEquals(
            ChangeFinishResult.FinishNotAvailable,
            repository.changeFinish("p1", Finish.HOLO)
        )
        http.enqueueError(409, "QUANTITY_OVERFLOW")
        assertEquals(
            ChangeFinishResult.QuantityOverflow,
            repository.changeFinish("p1", Finish.HOLO)
        )
        http.enqueueError(409, "SOMETHING_ELSE")
        assertEquals(
            ChangeFinishResult.Failed(RequestFailure.SERVER),
            repository.changeFinish("p1", Finish.HOLO)
        )
        http.enqueueError(500, "INTERNAL_ERROR")
        assertEquals(
            ChangeFinishResult.Failed(RequestFailure.SERVER),
            repository.changeFinish("p1", Finish.HOLO)
        )
        http.enqueue(200, possession.replace("\"holo\",\"quantity\"", "\"promo\",\"quantity\""))
        assertEquals(
            ChangeFinishResult.Failed(RequestFailure.SERVER),
            repository.changeFinish("p1", Finish.HOLO)
        )
    }

    @Test
    fun update_sendsAnAbsoluteQuantityWithTheFinish() = runTest {
        http.enqueue(200, possession)
        val result = repository.update("p1", Finish.HOLO, 5) as ChangeFinishResult.Success
        assertEquals(5, result.possession.quantity)
        val request = http.server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/collection/items/p1", request.url.encodedPath)
        val sent = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals(setOf("finish", "quantity"), sent.keys)
        assertEquals("5", sent.getValue("quantity").jsonPrimitive.content)
        http.enqueueError(400, "VALIDATION_FAILED", "quantity" to "NOT_POSITIVE")
        assertEquals(
            ChangeFinishResult.InvalidQuantity(QuantityError.NOT_POSITIVE),
            repository.update("p1", Finish.HOLO, 0)
        )
    }

    @Test
    fun remove_checksTheAcknowledgementAndMapsRefusals() = runTest {
        http.enqueue(200, """{"id":"p1"}""")
        assertEquals(RemoveResult.Success, repository.remove("p1"))
        val request = http.server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/collection/items/p1", request.url.encodedPath)
        http.enqueue(200, """{"id":"another"}""")
        assertEquals(RemoveResult.Failed(RequestFailure.SERVER), repository.remove("p1"))
        http.enqueue(200, "{}")
        assertEquals(RemoveResult.Failed(RequestFailure.SERVER), repository.remove("p1"))
        http.enqueueError(404, "ITEM_NOT_FOUND")
        assertEquals(RemoveResult.NotFound, repository.remove("p1"))
        http.enqueueError(409, "SOMETHING_ELSE")
        assertEquals(RemoveResult.Failed(RequestFailure.SERVER), repository.remove("p1"))
        http.enqueueError(401, "UNAUTHORIZED")
        assertEquals(RemoveResult.Failed(RequestFailure.SESSION_EXPIRED), repository.remove("p1"))
        http.enqueueError(429, "TOO_MANY_REQUESTS")
        assertEquals(RemoveResult.Failed(RequestFailure.TOO_MANY_REQUESTS), repository.remove("p1"))
        http.enqueueError(500, "INTERNAL_ERROR")
        assertEquals(RemoveResult.Failed(RequestFailure.SERVER), repository.remove("p1"))
    }

    @Test
    fun list_sendsTheSortOfTheFilter() = runTest {
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")

        repository.list(1)
        repository.list(1, InventoryFilter(sort = InventorySort.QUANTITY))

        assertEquals("set", http.server.takeRequest().url.queryParameter("sort"))
        assertEquals("quantity", http.server.takeRequest().url.queryParameter("sort"))
    }

    @Test
    fun sets_readsTheRows_withTheirCards_andNamesThePersonalOnes() = runTest {
        val unknown = possession.replace("\"id\":\"p1\"", "\"id\":\"p2\"")
            .replace("\"finish\":\"holo\"", "\"finish\":\"promo\"")
        http.enqueue(
            200,
            """{"items":[
                {"setId":"sv3pt5","setName":"151","cardCount":7,"items":[$possession,$unknown]},
                {"cardCount":1,"items":[]}
            ],"page":1,"pageSize":10,"total":12}"""
        )

        val result = repository.sets(
            1,
            InventoryFilter(name = " eev ", rarity = "Rare", finish = Finish.HOLO)
        )

        val page = (result as ShelvesResult.Success).shelves
        assertEquals(listOf("sv3pt5", InventoryFilter.PERSONAL_SET), page.items.map { it.key })
        assertEquals("151", page.items[0].setName)
        assertEquals(7, page.items[0].cardCount)
        // The possession with an unknown finish is left out; the personal row has no name.
        assertEquals(listOf("p1"), page.items[0].cards.flatMap { it.possessions }.map { it.id })
        assertNull(page.items[1].setName)
        assertTrue(page.hasMore)
        val request = http.server.takeRequest()
        assertEquals("/collection/sets", request.url.encodedPath)
        assertEquals("eev", request.url.queryParameter("name"))
        assertEquals("Rare", request.url.queryParameter("rarity"))
        assertEquals("holo", request.url.queryParameter("finish"))
        assertNull(request.url.queryParameter("sort"))
    }

    @Test
    fun sets_failures_areSorted() = runTest {
        http.enqueueError(401, "UNAUTHORIZED")
        assertEquals(ShelvesResult.Failed(RequestFailure.SESSION_EXPIRED), repository.sets(1))
        http.enqueueError(400, "VALIDATION_FAILED")
        assertEquals(ShelvesResult.Failed(RequestFailure.SERVER), repository.sets(1))
        http.enqueueError(429, "TOO_MANY_REQUESTS")
        assertEquals(ShelvesResult.Failed(RequestFailure.TOO_MANY_REQUESTS), repository.sets(1))
    }
}
