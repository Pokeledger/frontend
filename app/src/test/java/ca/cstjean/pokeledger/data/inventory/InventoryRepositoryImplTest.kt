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
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.CollectionSummary
import ca.cstjean.pokeledger.domain.inventory.CreateCardResult
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.QuantityError
import ca.cstjean.pokeledger.domain.inventory.QuantityFilter
import ca.cstjean.pokeledger.domain.inventory.RemoveResult
import ca.cstjean.pokeledger.domain.inventory.ShelfSort
import ca.cstjean.pokeledger.domain.inventory.ShelvesResult
import ca.cstjean.pokeledger.domain.inventory.SummaryResult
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
    private val changes = InventoryChanges()
    private val repository get() = InventoryRepositoryImpl(
        http.retrofit().create<InventoryApi>(),
        ApiCaller(http.json),
        changes
    )
    private val possession =
        """{"id":"p1","card":${CoreHttpTestSupport.CARD},"finish":"holo","quantity":5,"duplicates":4}"""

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
    fun list_sendsEveryCriterion_andReadsTheDoublesOfTheServer() = runTest {
        http.enqueue(200, """{"items":[$possession],"page":1,"pageSize":10,"total":1}""")
        val filter = InventoryFilter(
            text = " 133 ",
            field = SearchField.POKEDEX_NUMBER,
            setId = "sv3pt5",
            rarity = "Rare",
            finish = Finish.HOLO,
            quantity = QuantityFilter.AtLeast(2),
            sort = InventorySort.SET
        )

        val page = (repository.list(1, filter) as InventoryResult.Success).possessions

        assertEquals(4, page.items.single().duplicates)
        val url = http.server.takeRequest().url
        assertEquals("133", url.queryParameter("nationalPokedexNumber"))
        assertEquals("sv3pt5", url.queryParameter("setId"))
        assertEquals("Rare", url.queryParameter("rarity"))
        assertEquals("holo", url.queryParameter("finish"))
        assertEquals("2", url.queryParameter("minQuantity"))
        assertEquals("set", url.queryParameter("sort"))
        assertEquals("10", url.queryParameter("pageSize"))
        assertNull(url.queryParameter("name"))
        assertNull(url.queryParameter("quantity"))
    }

    @Test
    fun list_withoutCriteria_sendsOnlyThePageAndTheOrder() = runTest {
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")

        val page = (repository.list(1) as InventoryResult.Success).possessions

        assertTrue(page.items.isEmpty())
        val url = http.server.takeRequest().url
        assertEquals(setOf("page", "pageSize", "sort"), url.queryParameterNames)
        assertEquals("name", url.queryParameter("sort"))
    }

    @Test
    fun list_sendsAnExactQuantity_andATrimmedName() = runTest {
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")

        repository.list(1, InventoryFilter(text = " eev ", quantity = QuantityFilter.Exactly(1)))

        val url = http.server.takeRequest().url
        assertEquals("eev", url.queryParameter("name"))
        assertEquals("1", url.queryParameter("quantity"))
        assertNull(url.queryParameter("minQuantity"))
    }

    @Test
    fun aPossessionWithoutItsDoubles_breaksTheContract() = runTest {
        val withoutDuplicates = possession.replace(",\"duplicates\":4", "")
        http.enqueue(200, """{"items":[$withoutDuplicates],"page":1,"pageSize":10,"total":1}""")

        assertEquals(InventoryResult.Failed(RequestFailure.SERVER), repository.list(1))
    }

    @Test
    fun summary_sendsTheFiltersWithoutTheOrder_andReadsTheTotals() = runTest {
        http.enqueue(200, """{"copies":412,"distinctCards":25,"duplicates":38}""")

        val result = repository.summary(
            InventoryFilter(
                setId = "sv3pt5",
                quantity = QuantityFilter.DUPLICATES,
                sort = InventorySort.SET
            )
        )

        assertEquals(SummaryResult.Success(CollectionSummary(412, 25, 38)), result)
        val request = http.server.takeRequest()
        assertEquals("/collection/summary", request.url.encodedPath)
        assertEquals(setOf("setId", "minQuantity"), request.url.queryParameterNames)
    }

    @Test
    fun summary_failures_areSorted() = runTest {
        http.enqueueError(401, "UNAUTHORIZED")
        assertEquals(SummaryResult.Failed(RequestFailure.SESSION_EXPIRED), repository.summary())
        http.enqueueError(400, "VALIDATION_FAILED", "minQuantity" to "NOT_POSITIVE")
        assertEquals(SummaryResult.Failed(RequestFailure.SERVER), repository.summary())
        http.enqueueError(429, "TOO_MANY_REQUESTS")
        assertEquals(SummaryResult.Failed(RequestFailure.TOO_MANY_REQUESTS), repository.summary())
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

        assertEquals("name", http.server.takeRequest().url.queryParameter("sort"))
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
            InventoryFilter(
                text = " eev ",
                rarity = "Rare",
                finish = Finish.HOLO,
                quantity = QuantityFilter.AtLeast(2)
            )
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
        assertEquals("2", request.url.queryParameter("minQuantity"))
        assertNull(request.url.queryParameter("sort"))
    }

    @Test
    fun sets_sendTheOrderOfTheExtensions_onlyWhenItIsNotByName() = runTest {
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")

        repository.sets(1, InventoryFilter(shelfSort = ShelfSort.NAME))
        repository.sets(1, InventoryFilter(shelfSort = ShelfSort.CARDS_ASC))

        assertNull(http.server.takeRequest().url.queryParameter("sort"))
        assertEquals("cards_asc", http.server.takeRequest().url.queryParameter("sort"))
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

    @Test
    fun everyChangeAsked_marksTheListsStale_evenWhenItFails_butReadingDoesNot() = runTest {
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")
        http.enqueue(200, """{"copies":0,"distinctCards":0,"duplicates":0}""")
        repository.list(1)
        repository.summary()
        assertEquals(0, changes.version)

        http.enqueue(201, possession)
        add()
        http.enqueueError(500, "INTERNAL_ERROR")
        repository.update("p1", Finish.HOLO, 2)
        http.enqueue(200, possession)
        repository.changeFinish("p1", Finish.HOLO)
        http.enqueueError(404, "ITEM_NOT_FOUND")
        repository.remove("p1")

        assertEquals(4, changes.version)
    }

    @Test
    fun list_sendsTheAskedPageSize() = runTest {
        http.enqueue(200, """{"items":[],"page":2,"pageSize":50,"total":0}""")

        repository.list(2, InventoryFilter(), pageSize = 50)

        val url = http.server.takeRequest().url
        assertEquals("2", url.queryParameter("page"))
        assertEquals("50", url.queryParameter("pageSize"))
    }
}
