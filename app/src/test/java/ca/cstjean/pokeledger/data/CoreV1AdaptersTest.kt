package ca.cstjean.pokeledger.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.binders.BinderRepositoryImpl
import ca.cstjean.pokeledger.data.binders.remote.AddBinderItemDto
import ca.cstjean.pokeledger.data.binders.remote.BinderOrderRequestDto
import ca.cstjean.pokeledger.data.binders.remote.CoreBinderRoutes
import ca.cstjean.pokeledger.data.binders.remote.CoreV1BindersApi
import ca.cstjean.pokeledger.data.binders.remote.CreateBinderDto
import ca.cstjean.pokeledger.data.binders.remote.UpdateBinderDto
import ca.cstjean.pokeledger.data.catalog.CatalogRepositoryImpl
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.goals.mock.ConnectedMockGoalsApi
import ca.cstjean.pokeledger.data.goals.mock.MockGoalsApi
import ca.cstjean.pokeledger.data.goals.remote.GoalCreateRequestDto
import ca.cstjean.pokeledger.data.inventory.InventoryRepositoryImpl
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.CoreV1InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.binders.ReorderResult
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.SummaryResult
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.create

/** Wire shapes of Core v0.2.0-preview, exercised through actual HTTP. */
@RunWith(AndroidJUnit4::class)
class CoreV1AdaptersTest {
    private val http = CoreHttpTestSupport()
    private val simulation = TestServer(seed = TestServer::emptySeed)
    private val retrofit get() = http.retrofit()
    private val catalog get() = CoreV1CatalogApi(
        retrofit.create<CatalogApi>(),
        MockCatalogApi(http.json, 0),
        simulation.server
    )
    private val inventory get() = CoreV1InventoryApi(
        retrofit.create<InventoryApi>(),
        MockInventoryApi(http.json, simulation.server, 0),
        simulation.server
    )
    private val binders get() =
        CoreV1BindersApi(retrofit.create<CoreBinderRoutes>(), simulation.server)
    private val card = CoreHttpTestSupport.CARD
    private fun item(id: String = "12", quantity: Int = 2) =
        """{"id":"$id","card":$card,"finish":"holo","quantity":$quantity,"duplicates":${quantity - 1}}"""

    private fun page(items: String, total: Int, page: Int = 1) =
        """{"items":[$items],"page":$page,"pageSize":100,"total":$total}"""

    private val entry get() = """{"id":"3","position":1,"possession":${item()}}"""

    private fun binder(revision: Int = 2, entries: String = entry) =
        """{"id":"7","name":"Collection","color":"#AA0000","revision":$revision,""" +
            """"sort":"custom","entries":[$entries],"coverage":null}"""

    @Before
    fun start() = runTest {
        http.start()
        simulation.signIn()
    }

    @After
    fun close() = http.close()

    @Test
    fun localPhotoOverlayPreservesCoreDuplicateCount() = runTest {
        val wire = item().replace("\"duplicates\":1", "\"duplicates\":7")
        http.enqueue(200, page(wire, 1))
        assertEquals(7, inventory.listItems(1, 100).body()!!.items.single().duplicates)
    }

    @Test
    fun completeReadsShareOneSnapshotAndExpireIt() = runTest {
        var now = 0L
        val api = CoreV1CatalogApi(
            retrofit.create<CatalogApi>(),
            MockCatalogApi(http.json, 0),
            simulation.server,
            { now }
        )
        http.enqueue(200, page(card, 1))
        api.allCards()
        api.allCards()
        assertEquals(1, http.server.requestCount)
        now = 30_000_000_001L
        http.enqueue(200, page(card.replace("c1", "c2"), 1))
        assertEquals("c2", api.allCards().single().id)
        assertEquals(2, http.server.requestCount)
    }

    @Test
    fun failedSnapshotsAreNotCachedAndAnotherSessionCannotReuseThem() = runTest {
        val api = catalog
        http.enqueueError(503, "SERVICE_UNAVAILABLE")
        assertTrue(runCatching { api.allCards() }.isFailure)
        http.enqueue(200, page(card, 1))
        api.allCards()
        simulation.token = "another-session"
        http.enqueue(200, page(card.replace("c1", "c2"), 1))
        assertEquals("c2", api.allCards().single().id)
        assertEquals(3, http.server.requestCount)
    }

    @Test
    fun forcedMockReadAndExplicitInvalidationRefreshSnapshots() = runTest {
        val api = catalog
        http.enqueue(200, page(card, 1))
        api.allCards()
        http.enqueue(200, page(card, 1))
        api.allCards(rememberForMocks = true)
        api.invalidateSnapshot()
        http.enqueue(200, page(card.replace("c1", "c2"), 1))
        assertEquals("c2", api.allCards().single().id)
        assertEquals(3, http.server.requestCount)
    }

    @Test
    fun extensionsComeFromCoreWithTheirDatesButWithoutTheUnreliablePrintedTotal() = runTest {
        http.enqueue(
            200,
            """{"items":[{"id":"sv3pt5","name":"151","printedTotal":207,""" +
                """"releaseDate":"2023-09-22","supported":true},""" +
                """{"id":"empty","name":"Empty set","printedTotal":0,"releaseDate":null,""" +
                """"supported":true}]}"""
        )
        val result = catalog.sets(" 151 ", "name_asc").body()!!.items
        assertEquals(listOf("sv3pt5", "empty"), result.map { it.id })
        assertEquals("2023-09-22", result.first().releaseDate)
        assertTrue(result.all { it.printedTotal == null })
        val request = http.server.takeRequest()
        assertEquals("/sets", request.url.encodedPath)
        assertEquals("151", request.url.queryParameter("name"))
        assertEquals("name_asc", request.url.queryParameter("sort"))
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun aFailedExtensionListKeepsItsStatus() = runTest {
        http.enqueueError(503, "SERVICE_UNAVAILABLE")
        assertEquals(503, catalog.sets().code())
    }

    @Test
    fun finishAndSortAreFilteredByCoreInOneRequest() = runTest {
        http.enqueue(200, page(card.replace("c1", "c2"), 1))
        val repository = CatalogRepositoryImpl(catalog, ApiCaller(http.json))
        val result = repository.browse(CardQuery(finish = Finish.HOLO), 1) as SearchResult.Success
        assertEquals(listOf("c2"), result.cards.items.map { it.id })
        val request = http.server.takeRequest()
        assertEquals("/catalog/cards", request.url.encodedPath)
        assertEquals("holo", request.url.queryParameter("finish"))
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun theNameOrderIsAskedOfCore() = runTest {
        http.enqueue(200, page(card, 1))
        catalog.cards(name = "Eevee", page = 1, pageSize = 20, sort = "name_asc")
        assertEquals("name_asc", http.server.takeRequest().url.queryParameter("sort"))
    }

    @Test
    fun theSummaryIsCoreOwnOverTheWholeFilteredCollection() = runTest {
        http.enqueue(200, """{"copies":7,"distinctCards":1,"duplicates":5}""")
        val summary = inventory.summary(finish = "holo").body()!!
        assertEquals(7L, summary.copies)
        assertEquals(5L, summary.duplicates)
        assertEquals(1, summary.distinctCards)
        val request = http.server.takeRequest()
        assertEquals("/collection/summary", request.url.encodedPath)
        assertEquals("holo", request.url.queryParameter("finish"))
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun shelvesArePagedByCoreAndHideThePrintedTotal() = runTest {
        http.enqueue(
            200,
            """{"items":[{"setId":"sv3pt5","setName":"151","cardCount":1,"items":[${item()}]},""" +
                """{"cardCount":1,"items":[${item("13")}]}],"page":2,"pageSize":10,"total":12}"""
        )
        val result = inventory.listSets(2, 10, sort = "cards").body()!!
        assertEquals(12, result.total)
        assertEquals(listOf("sv3pt5", null), result.items.map { it.setId })
        assertNull(result.items.first().items.single().card.printedTotal)
        val request = http.server.takeRequest()
        assertEquals("/collection/sets", request.url.encodedPath)
        assertEquals("2", request.url.queryParameter("page"))
        assertEquals("cards", request.url.queryParameter("sort"))
    }

    @Test
    fun sessionRejectionKeepsItsMeaning() = runTest {
        http.enqueueError(401, "UNAUTHORIZED")
        val repository =
            InventoryRepositoryImpl(inventory, ApiCaller(http.json), InventoryChanges())
        val result = repository.summary() as SummaryResult.Failed
        assertEquals(RequestFailure.SESSION_EXPIRED, result.failure)
    }

    @Test
    fun binderListsForACardAreCoresSingleAnswer() = runTest {
        http.enqueue(
            200,
            """{"items":[{"id":"7","name":"Collection","cardCount":4,"possessionIds":["12"],""" +
                """"color":"#AA0000","revision":3},""" +
                """{"id":"8","name":"Collection 2","cardCount":0,"possessionIds":[],""" +
                """"color":null,"revision":0}]}"""
        )
        val result = binders.listBinders("c1", "Coll").body()!!.items
        // Since Core v0.3.0 (P2A26E1-188), `cardId` lists every binder and limits `possessionIds` to the card.
        assertEquals(listOf("7", "8"), result.map { it.id })
        assertEquals(listOf("12"), result.first().possessionIds)
        assertEquals(emptyList<String>(), result.last().possessionIds)
        assertEquals("#AA0000", result.first().color)
        assertEquals(3, result.first().revision)
        val request = http.server.takeRequest()
        assertEquals("2", request.headers["X-PokeLedger-Binders-Version"])
        assertEquals("c1", request.url.queryParameter("cardId"))
        assertEquals("Coll", request.url.queryParameter("name"))
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun binderListsWithoutACardAskCoreOnce() = runTest {
        http.enqueue(200, """{"items":[]}""")
        assertTrue(binders.listBinders(null, null).body()!!.items.isEmpty())
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun binderDetailsAreSortedByCoreEvenForLineage() = runTest {
        val coverage = "\"coverage\":{\"known\":1,\"total\":1}"
        http.enqueue(200, binder().replace("\"coverage\":null", coverage))
        val result = binders.getBinder("7", BinderSort.LINEAGE.apiValue).body()!!
        assertEquals("3", result.entries.single().id)
        assertEquals(1, result.entries.single().position)
        assertEquals(1, result.coverage!!.known)
        assertNull(result.entries.single().possession.card.printedTotal)
        val request = http.server.takeRequest()
        assertEquals("/binders/7", request.url.encodedPath)
        assertEquals("lineage", request.url.queryParameter("sort"))
        assertEquals("2", request.headers["X-PokeLedger-Binders-Version"])
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun removingABinderEntrySendsTheRevisionAndAnswersTheBinder() = runTest {
        http.enqueue(200, binder(revision = 3, entries = ""))
        val result = binders.removeItem("7", "12", 2).body()!!
        assertEquals(3, result.revision)
        assertTrue(result.entries.isEmpty())
        val request = http.server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/binders/7/items/12", request.url.encodedPath)
        assertEquals("2", request.url.queryParameter("expectedRevision"))
        assertEquals("2", request.headers["X-PokeLedger-Binders-Version"])
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun aStaleRevisionIsCoresRefusal() = runTest {
        http.enqueueError(409, "REVISION_CONFLICT")
        assertEquals(409, binders.removeItem("7", "12", 2).code())
        http.enqueueError(409, "REVISION_CONFLICT")
        assertEquals(409, binders.addItem("7", AddBinderItemDto("12", 2)).code())
        http.enqueueError(409, "REVISION_CONFLICT")
        assertEquals(409, binders.updateBinder("7", UpdateBinderDto("A", null, 2)).code())
        assertEquals(3, http.server.requestCount)
    }

    @Test
    fun addingAnEntrySendsTheRevisionAndAnswersTheBinder() = runTest {
        http.enqueue(201, binder(revision = 3))
        val result = binders.addItem("7", AddBinderItemDto("12", 2)).body()!!
        assertEquals("Eevee", result.entries.single().possession.card.name)
        assertNull(result.entries.single().possession.card.printedTotal)
        val post = http.server.takeRequest()
        assertEquals("POST", post.method)
        assertEquals("""{"itemId":12,"expectedRevision":2}""", post.body!!.utf8())
        assertEquals("2", post.headers["X-PokeLedger-Binders-Version"])
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun aPossessionAlreadyPlacedIsRefusedFromCoresUnchangedRevision() = runTest {
        // Core links the same possession again without a change: the revision it answers is the one sent.
        http.enqueue(200, binder(revision = 2))
        val response = binders.addItem("7", AddBinderItemDto("12", 2))
        assertEquals(409, response.code())
        assertTrue(response.errorBody()!!.string().contains("ALREADY_IN_BINDER"))
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun aCardAlreadyInTheBinderKeepsCoreRefusal() = runTest {
        http.enqueueError(409, "CARD_ALREADY_IN_BINDER")
        assertEquals(409, binders.addItem("7", AddBinderItemDto("12", 2)).code())
    }

    @Test
    fun theOrderIsSavedAtOnceByCore() = runTest {
        http.enqueue(200, binder(revision = 4))
        val result = binders.reorder("7", BinderOrderRequestDto(listOf("3"), 3)).body()!!
        assertEquals(4, result.revision)
        val request = http.server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/binders/7/order", request.url.encodedPath)
        assertEquals("""{"entryIds":["3"],"expectedRevision":3}""", request.body!!.utf8())
    }

    @Test
    fun coreOrderRefusalsAreNeverPartialSaves() = runTest {
        http.enqueueError(409, "REVISION_CONFLICT")
        val repository = BinderRepositoryImpl(binders, ApiCaller(http.json))
        assertEquals(ReorderResult.OutOfDate, repository.reorder("7", listOf("3"), 0))
    }

    @Test
    fun pokemonSpeciesComeFromCore() = runTest {
        http.enqueue(200, """{"items":[{"nationalPokedexNumber":133,"name":"Eevee"}]}""")
        val species = catalog.pokemon(nationalPokedexNumber = 133).body()!!.items.single()
        assertEquals("Eevee", species.name)
        val request = http.server.takeRequest()
        assertEquals("/pokemon", request.url.encodedPath)
        assertEquals("133", request.url.queryParameter("nationalPokedexNumber"))
    }

    @Test
    fun collectorNumbersAreOneRequestNormalizedByCore() = runTest {
        http.enqueue(200, page(card, 1))
        val result =
            catalog.cards(number = "0133/165", finish = "holo", page = 2, pageSize = 10).body()!!
        assertEquals(1, result.total)
        val request = http.server.takeRequest().url
        assertEquals("0133", request.queryParameter("number"))
        assertEquals("holo", request.queryParameter("finish"))
        assertEquals("2", request.queryParameter("page"))
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun simulatedScanMatchingReturnsOnlyRealCatalogCandidates() = runTest {
        http.enqueue(200, page(card.replace("c1", "actual-core-id"), 1))
        val result = catalog.matchCards(name = "Eevee", page = 1, pageSize = 10).body()!!
        assertEquals(listOf("actual-core-id"), result.items.map { it.id })
        assertEquals("/catalog/cards", http.server.takeRequest().url.encodedPath)
    }

    @Test
    fun realScanMatching_asksCoreItsMatchRoute_withoutSimulation() = runTest {
        val remote = retrofit.create<CatalogApi>()
        val api = CoreV1CatalogApi(remote, remote, simulation.server)
        http.enqueue(200, page(card, 1))

        val result = api.matchCards(
            name = "Eevee",
            collectorNumber = "133/165",
            pokedexNumber = 133,
            page = 1,
            pageSize = 10
        ).body()!!

        assertEquals(listOf("c1"), result.items.map { it.id })
        val request = http.server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/catalog/cards/match", request.url.encodedPath)
        assertEquals("133/165", request.url.queryParameter("collectorNumber"))
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun scanPagesReuseTheirFilteredCandidates() = runTest {
        val api = catalog
        http.enqueue(200, page(card, 1))
        assertEquals(1, api.matchCards(name = "Eevee", page = 1, pageSize = 1).body()!!.total)
        assertTrue(
            api.matchCards(name = "Eevee", page = 2, pageSize = 1).body()!!.items.isEmpty()
        )
        assertEquals(1, http.server.requestCount)
        assertEquals("Eevee", http.server.takeRequest().url.queryParameter("name"))
    }

    @Test
    fun binderCreationSendsTheColourAndLetsCoreDefaultTheCompleteFlag() = runTest {
        http.enqueue(
            201,
            """{"id":"7","name":"New","color":"#AA0000","revision":0,"sort":"custom","entries":[]}"""
        )
        val created = binders.createBinder(CreateBinderDto("New", "#AA0000")).body()!!
        assertEquals("7", created.id)
        assertEquals("#AA0000", created.color)
        assertEquals(0, created.cardCount)
        val request = http.server.takeRequest()
        assertEquals("""{"name":"New","color":"#AA0000"}""", request.body!!.utf8())
        assertEquals("2", request.headers["X-PokeLedger-Binders-Version"])
    }

    @Test
    fun binderUpdateSendsNameColourAndRevisionToCore() = runTest {
        http.enqueue(200, binder(revision = 3).replace("\"color\":\"#AA0000\"", "\"color\":null"))
        val updated = binders.updateBinder("7", UpdateBinderDto("Renamed", null, 2)).body()!!
        assertEquals(3, updated.revision)
        assertEquals(1, updated.cardCount)
        assertNull(updated.color)
        val update = http.server.takeRequest()
        assertEquals("PUT", update.method)
        assertEquals(
            """{"name":"Renamed","color":null,"expectedRevision":2}""",
            update.body!!.utf8()
        )
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun deletingABinderRequiresTheServersAcknowledgement() = runTest {
        http.enqueue(200, """{"deleted":true}""")
        assertEquals("7", binders.deleteBinder("7").body()!!.id)
        assertEquals("DELETE", http.server.takeRequest().method)
    }

    @Test
    fun simulatedExportReadsTheCompleteRealInventoryFirst() = runTest {
        http.enqueue(200, page(item(), 2))
        http.enqueue(200, page(item("13"), 2, 2))
        val csv = inventory.exportInventory().body()!!.string()
        assertTrue(csv.contains("Eevee"))
        assertEquals(2, http.server.requestCount)
    }

    @Test
    fun realExportIsCoreOwnFile() = runTest {
        val remote = retrofit.create<InventoryApi>()
        val real = CoreV1InventoryApi(remote, remote, simulation.server)
        val header = "pokeledger_card_id,finish,quantity,set_name,number,name,variant,language,game"
        http.enqueue(200, "$header\r\n")
        assertTrue(real.exportInventory().body()!!.string().startsWith("pokeledger_card_id"))
        assertEquals("/collection/export", http.server.takeRequest().url.encodedPath)
    }

    @Test
    fun realCoverAndPhotoRoutesAreCoreOwn() = runTest {
        val remote = retrofit.create<InventoryApi>()
        val real = CoreV1InventoryApi(remote, remote, simulation.server)
        http.enqueue(200, item())
        real.setCover("12")
        val cover = http.server.takeRequest()
        assertEquals("PUT", cover.method)
        assertEquals("/collection/items/12/cover", cover.url.encodedPath)
        http.enqueue(200, item())
        real.removePhoto("12")
        assertEquals("/collection/items/12/photo", http.server.takeRequest().url.encodedPath)
    }

    @Test
    fun simulatedCoverUsesTheRealCopyAndSurvivesARealReread() = runTest {
        http.enqueue(200, page(item(), 1))
        assertTrue(inventory.setCover("12").body()!!.cover)
        http.enqueue(200, page(item(), 1))
        assertTrue(inventory.listItems(1, 10).body()!!.items.single().cover)
    }

    @Test
    fun simulatedPhotoRefusesAPossessionRemovedOnAnotherPhone() = runTest {
        http.enqueue(200, page(item(), 1))
        inventory.listItems(1, 10)
        http.enqueue(200, page("", 0))
        assertEquals(404, inventory.removePhoto("12").code())
    }

    @Test
    fun realServicesDoNotPersistTheInventoryInTheSimulatedStore() = runTest {
        val remote = retrofit.create<InventoryApi>()
        val real = CoreV1InventoryApi(remote, remote, simulation.server)
        val before = simulation.storage.read()
        http.enqueue(200, page(item(), 1))
        assertEquals(1, real.listItems(1, 10).body()!!.items.size)
        assertEquals(before, simulation.storage.read())
    }

    @Test
    fun simulatedSetGoalsAcceptRealCatalogIdsAndQuantities() = runTest {
        val goals = ConnectedMockGoalsApi(
            MockGoalsApi(http.json, simulation.server, 0),
            catalog,
            inventory,
            simulation.server
        )
        http.enqueue(200, page("", 0))
        http.enqueue(200, page(card.replace("c1", "real-card").replace("sv3pt5", "real-set"), 1))
        val result = goals.createGoal(
            GoalCreateRequestDto(
                name = "Real extension",
                kind = "set",
                setId = "real-set",
                defaultPriority = "medium",
                targets = emptyList()
            )
        )
        assertTrue(result.isSuccessful)
        assertEquals("real-card", result.body()!!.targets.single().card.id)
        assertEquals(0, result.body()!!.targets.single().owned)
        assertEquals(2, http.server.requestCount)
    }

    @Test
    fun numberOnlyScan_asksThePrintedNumberOnce_andDoesNotInventAPrintedDenominator() = runTest {
        http.enqueue(200, page(card, 1))
        val response =
            catalog.matchCards(collectorNumber = "0133/165", page = 1, pageSize = 10).body()!!
        assertEquals(1, response.total)
        assertEquals(null, response.items.single().printedTotal)
        // Core ignores the leading zeros (P2A26E1-191): one read.
        assertEquals("0133", http.server.takeRequest().url.queryParameter("number"))
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun cardsFromEveryCoreRoute_neverShowTheSetTotalAsPrinted() {
        // Goals, offers, friends' binders and import read cards outside these adapters (seen "51/64" on the
        // phone): the mapper itself ignores Core's total, and keeps the simulated catalogue's.
        val dto = http.json.decodeFromString<CatalogCardDto>(card)
        assertEquals("133", dto.toDomain(trustPrintedTotal = false).collectorNumber)
        assertEquals("133/165", dto.toDomain(trustPrintedTotal = true).collectorNumber)
    }

    @Test
    fun coreTotals_areNotPresentedAsPrintedCardNumbers() = runTest {
        http.enqueue(200, card)
        assertEquals(null, catalog.card("c1").body()!!.printedTotal)
        http.enqueue(200, page(card, 1))
        assertEquals(
            null,
            catalog.cards(page = 1, pageSize = 100).body()!!.items.single().printedTotal
        )
        http.enqueue(200, page(item(), 1))
        assertEquals(null, inventory.listItems(1, 100).body()!!.items.single().card.printedTotal)
    }
}
