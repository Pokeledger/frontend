package ca.cstjean.pokeledger.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.binders.BinderRepositoryImpl
import ca.cstjean.pokeledger.data.binders.remote.BinderOrderRequestDto
import ca.cstjean.pokeledger.data.binders.remote.CoreV1BinderRoutes
import ca.cstjean.pokeledger.data.binders.remote.CoreV1BindersApi
import ca.cstjean.pokeledger.data.catalog.CatalogRepositoryImpl
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1LocalRoutes
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.inventory.InventoryRepositoryImpl
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.CoreV1InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.binders.ReorderResult
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.SummaryResult
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.create

/** Wire shapes from the four main/v0.1.0 releases, exercised through actual HTTP. */
@RunWith(AndroidJUnit4::class)
class CoreV1AdaptersTest {
    private val http = CoreHttpTestSupport()
    private val simulation = TestServer(seed = TestServer::emptySeed)
    private val retrofit get() = http.retrofit()
    private val catalog get() = CoreV1CatalogApi(
        retrofit.create<CatalogApi>(),
        MockCatalogApi(http.json, 0),
        retrofit.create<CoreV1LocalRoutes>(),
        simulation.server
    )
    private val inventory get() = CoreV1InventoryApi(
        retrofit.create<InventoryApi>(),
        MockInventoryApi(http.json, simulation.server, 0),
        simulation.server,
        retrofit.create<CoreV1LocalRoutes>()
    )
    private val binders get() = CoreV1BindersApi(
        retrofit.create<CoreV1BinderRoutes>(),
        inventory,
        catalog,
        simulation.server
    )
    private val card = CoreHttpTestSupport.CARD
    private fun item(id: String = "12", quantity: Int = 2) =
        """{"id":"$id","card":$card,"finish":"holo","quantity":$quantity,"duplicates":${quantity - 1}}"""

    private fun page(items: String, total: Int, page: Int = 1) =
        """{"items":[$items],"page":$page,"pageSize":100,"total":$total}"""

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
    fun metadataReadersShareOneCompleteSnapshotAndExpireIt() = runTest {
        var now = 0L
        val api = CoreV1CatalogApi(
            retrofit.create<CatalogApi>(),
            MockCatalogApi(http.json, 0),
            retrofit.create<CoreV1LocalRoutes>(),
            simulation.server,
            { now }
        )
        http.enqueue(200, page(card, 1))
        val sets = async { api.sets().body()!!.items }
        val pokemon = async { api.pokemon().body()!!.items }
        assertEquals(1, sets.await().size)
        assertEquals(1, pokemon.await().size)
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
        assertEquals(503, api.sets().code())
        http.enqueue(200, page(card, 1))
        api.sets()
        simulation.token = "another-session"
        http.enqueue(200, page(card.replace("c1", "c2"), 1))
        assertEquals("c2", api.allCards().single().id)
        assertEquals(3, http.server.requestCount)
    }

    @Test
    fun forcedMockReadAndSuccessfulVerificationInvalidateSnapshots() = runTest {
        val api = catalog
        http.enqueue(200, page(card, 1))
        api.allCards()
        http.enqueue(200, page(card, 1))
        api.allCards(rememberForMocks = true)
        http.enqueue(200, """{"status":"found","id":"c1"}""")
        http.enqueue(200, card)
        api.verify(
            ca.cstjean.pokeledger.data.catalog.remote.VerifyRequestDto(
                name = "Eevee",
                collectorNumber = "133",
                setId = "sv3pt5"
            )
        )
        http.enqueue(200, page(card.replace("c1", "c2"), 1))
        assertEquals("c2", api.allCards().single().id)
        assertEquals(5, http.server.requestCount)
    }

    @Test
    fun extensionListReadsEveryPageAndDoesNotCallAnUnreleasedRoute() = runTest {
        http.enqueue(200, page(card, 2))
        http.enqueue(
            200,
            page(
                card.replace("c1", "c2").replace("sv3pt5", "sv8").replace("151", "Surging Sparks"),
                2,
                2
            )
        )
        val result = catalog.sets().body()!!.items
        assertEquals(setOf("sv3pt5", "sv8"), result.map { it.id }.toSet())
        assertEquals("/catalog/cards", http.server.takeRequest().url.encodedPath)
        assertEquals("2", http.server.takeRequest().url.queryParameter("page"))
    }

    @Test
    fun aFailedLaterPageNeverBecomesAPartialExtensionList() = runTest {
        http.enqueue(200, page(card, 2))
        http.enqueueError(503, "SERVICE_UNAVAILABLE")
        assertEquals(503, catalog.sets().code())
    }

    @Test
    fun finishFilteringHappensBeforePaginationWithoutSendingAnUnsupportedParameter() = runTest {
        http.enqueue(200, page(card.replace("\"normal\",\"holo\"", "\"normal\""), 2))
        http.enqueue(200, page(card.replace("c1", "c2"), 2, 2))
        val repository = CatalogRepositoryImpl(catalog, ApiCaller(http.json))
        val result = repository.browse(CardQuery(finish = Finish.HOLO), 1) as SearchResult.Success
        assertEquals(listOf("c2"), result.cards.items.map { it.id })
        repeat(2) { assertFalse("finish" in http.server.takeRequest().url.queryParameterNames) }
    }

    @Test
    fun globalFinishPaginationReusesTheCompleteCatalogSnapshot() = runTest {
        val api = catalog
        http.enqueue(200, page(card + "," + card.replace("c1", "c2"), 2))
        assertEquals(
            "c1",
            api.cards(finish = "holo", page = 1, pageSize = 1).body()!!.items.single().id
        )
        assertEquals(
            "c2",
            api.cards(finish = "holo", page = 2, pageSize = 1).body()!!.items.single().id
        )
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun localCreationInvalidatesTheCatalogSnapshot() = runTest {
        val api = catalog
        val real = CoreV1InventoryApi(
            retrofit.create<InventoryApi>(),
            MockInventoryApi(http.json, simulation.server, 0),
            simulation.server,
            retrofit.create<CoreV1LocalRoutes>(),
            catalog = api
        )
        http.enqueue(200, page(card, 1))
        api.allCards()
        http.enqueue(201, item())
        real.addLocal(
            ca.cstjean.pokeledger.data.catalog.remote.CoreV1LocalItem(
                "Personal",
                "7",
                "sv3pt5",
                "normal",
                1
            )
        )
        http.enqueue(200, page(card.replace("c1", "c2"), 1))
        assertEquals("c2", api.allCards().single().id)
        assertEquals(3, http.server.requestCount)
    }

    @Test
    fun aggregatesUseAllPossessionsAndTheServersDuplicateCounts() = runTest {
        http.enqueue(200, page(item(quantity = 4), 2))
        http.enqueue(200, page(item("13", 3), 2, 2))
        val summary = inventory.summary().body()!!
        assertEquals(7L, summary.copies)
        assertEquals(5L, summary.duplicates)
        assertEquals(1, summary.distinctCards)
        repeat(2) { assertEquals("/collection/items", http.server.takeRequest().url.encodedPath) }
    }

    @Test
    fun shelvesGroupFinishesWithoutCountingThemAsDifferentCards() = runTest {
        http.enqueue(200, page(item() + "," + item("13").replace("holo", "normal"), 2))
        val shelf = inventory.listSets(1, 10).body()!!.items.single()
        assertEquals(1, shelf.cardCount)
        assertEquals(2, shelf.items.size)
    }

    @Test
    fun sessionRejectionKeepsItsMeaningThroughAnAggregate() = runTest {
        http.enqueueError(401, "UNAUTHORIZED")
        val repository =
            InventoryRepositoryImpl(inventory, ApiCaller(http.json), InventoryChanges())
        val result = repository.summary() as SummaryResult.Failed
        assertEquals(RequestFailure.SESSION_EXPIRED, result.failure)
    }

    @Test
    fun localPreparationDoesNotWriteUntilConfirmation() = runTest {
        val repository =
            InventoryRepositoryImpl(inventory, ApiCaller(http.json), InventoryChanges())
        val draft = LocalCardDraft("Personal", "7", verificationSetId = "sv3pt5")
        repository.createLocalCard(draft, "core-v1-recheck-on-add")
        assertEquals(0, http.server.requestCount)
        http.enqueue(201, item(quantity = 3))
        assertTrue(repository.addLocal(draft, Finish.HOLO, 3) is AddResult.Success)
        val request = http.server.takeRequest()
        assertEquals("/collection/items/local", request.url.encodedPath)
        assertTrue(request.body!!.utf8().contains("\"quantity\":3"))
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun binderSummariesJoinReleasedArraysAndUseNumericPossessionIds() = runTest {
        http.enqueue(200, page(item(), 1))
        http.enqueue(200, """[{"id":7,"name":"Collection"}]""")
        http.enqueue(200, """[{"id":3,"itemId":12,"position":0}]""")
        val result = binders.listBinders("c1").body()!!.items.single()
        assertEquals("7", result.id)
        assertEquals(1, result.cardCount)
        assertEquals(listOf("12"), result.possessionIds)
    }

    @Test
    fun binderDetailUsesTheRealPossessionAndConvertsZeroBasedPositions() = runTest {
        http.enqueue(200, """{"id":7,"name":"Collection"}""")
        http.enqueue(200, """[{"id":3,"itemId":12,"position":0}]""")
        http.enqueue(200, page(item(), 1))
        val result = binders.getBinder("7", BinderSort.CUSTOM.apiValue).body()!!
        assertEquals("3", result.entries.single().id)
        assertEquals(1, result.entries.single().position)
        assertEquals("Eevee", result.entries.single().possession.card.name)
    }

    @Test
    fun removingABinderEntryAddressesThePossessionNotTheLinkId() = runTest {
        http.enqueue(200, """[{"id":3,"itemId":12,"position":0}]""")
        http.enqueue(200, """{"deleted":true}""")
        assertTrue(binders.removeItem("7", "12", 0).isSuccessful)
        http.server.takeRequest()
        val request = http.server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/binders/7/items/12", request.url.encodedPath)
    }

    @Test
    fun incompleteOrderIsRejectedBeforeAnyMove() = runTest {
        http.enqueue(200, """[{"id":3,"itemId":12,"position":0}]""")
        val repository = BinderRepositoryImpl(binders, ApiCaller(http.json))
        assertEquals(ReorderResult.OutOfDate, repository.reorder("7", emptyList(), 0))
        assertEquals(1, http.server.requestCount)
    }

    @Test
    fun failureAfterTheFirstMoveReportsPossiblePartialSave() = runTest {
        http.enqueue(
            200,
            """[{"id":3,"itemId":12,"position":0},{"id":4,"itemId":13,"position":1}]"""
        )
        http.enqueue(200, """{"id":4,"itemId":13,"position":0}""")
        http.enqueueError(500, "INTERNAL_ERROR")
        val repository = BinderRepositoryImpl(binders, ApiCaller(http.json))
        assertEquals(ReorderResult.PartiallySaved, repository.reorder("7", listOf("4", "3"), 0))
        http.server.takeRequest()
        assertEquals("/binders/7/items/13", http.server.takeRequest().url.encodedPath)
        assertEquals("/binders/7/items/12", http.server.takeRequest().url.encodedPath)
    }

    @Test
    fun unreadableMoveResponseAlsoReportsPossiblePartialSave() = runTest {
        http.enqueue(
            200,
            """[{"id":3,"itemId":12,"position":0},{"id":4,"itemId":13,"position":1}]"""
        )
        http.enqueue(200, """{"id":4,"itemId":13,"position":0}""")
        http.enqueue(200, "{}")
        val repository = BinderRepositoryImpl(binders, ApiCaller(http.json))
        assertEquals(ReorderResult.PartiallySaved, repository.reorder("7", listOf("4", "3"), 0))
        assertEquals(3, http.server.requestCount)
    }

    @Test
    fun pokemonChoicesNeverInventSpeciesNamesFromCardNames() = runTest {
        http.enqueue(200, page(card, 1))
        val species = catalog.pokemon().body()!!.items.single()
        assertEquals(133, species.nationalPokedexNumber)
        assertEquals("#133", species.name)
    }

    @Test
    fun collectorNumbersAreNormalizedWithoutSendingAnExactUnsupportedComparison() = runTest {
        http.enqueue(200, page(card, 1))
        val result = catalog.cards(number = "0133/165", page = 1, pageSize = 10).body()!!
        assertEquals(1, result.items.size)
        assertFalse("number" in http.server.takeRequest().url.queryParameterNames)
    }

    @Test
    fun simulatedScanMatchingReturnsOnlyRealCatalogCandidates() = runTest {
        http.enqueue(200, page(card.replace("c1", "actual-core-id"), 1))
        val result = catalog.matchCards(
            ca.cstjean.pokeledger.data.catalog.remote.MatchRequestDto(name = "Eevee"),
            1,
            10
        ).body()!!
        assertEquals(listOf("actual-core-id"), result.items.map { it.id })
        assertEquals("/catalog/cards", http.server.takeRequest().url.encodedPath)
    }

    @Test
    fun scanPagesReuseTheirFilteredCandidates() = runTest {
        val api = catalog
        http.enqueue(200, page(card, 1))
        val request = ca.cstjean.pokeledger.data.catalog.remote.MatchRequestDto(name = "Eevee")
        assertEquals(1, api.matchCards(request, 1, 1).body()!!.total)
        assertTrue(api.matchCards(request, 2, 1).body()!!.items.isEmpty())
        assertEquals(1, http.server.requestCount)
        assertEquals("Eevee", http.server.takeRequest().url.queryParameter("name"))
    }

    @Test
    fun anEmptyBinderNeverDownloadsInventoryOrCatalog_evenForLineage() = runTest {
        http.enqueue(200, """{"id":7,"name":"Empty"}""")
        http.enqueue(200, "[]")
        assertTrue(binders.getBinder("7", BinderSort.LINEAGE.apiValue).body()!!.entries.isEmpty())
        assertEquals(2, http.server.requestCount)
    }

    @Test
    fun verificationUsesTheReleasedCriteriaAndRereadsTheFoundCard() = runTest {
        http.enqueue(200, """{"status":"found","id":"c1"}""")
        http.enqueue(200, card)
        val result = catalog.verify(
            ca.cstjean.pokeledger.data.catalog.remote.VerifyRequestDto("Eevee", "133", "sv3pt5")
        ).body()!!
        assertEquals("found", result.verdict)
        assertEquals("c1", result.matches.single().id)
        val request = http.server.takeRequest()
        assertEquals("/catalog/verify", request.url.encodedPath)
        val body = request.body!!.utf8()
        assertTrue(body.contains("\"criteria\""))
        assertTrue(body.contains("\"type\":\"card\""))
        assertEquals("/catalog/cards/c1", http.server.takeRequest().url.encodedPath)
    }

    @Test
    fun absentAndUnavailableVerificationDoNotCreateAnything() = runTest {
        val request = ca.cstjean.pokeledger.data.catalog.remote.VerifyRequestDto(
            "Personal",
            "7",
            "sv3pt5"
        )
        http.enqueue(200, """{"status":"absent"}""")
        assertEquals("absent", catalog.verify(request).body()!!.verdict)
        http.enqueue(200, """{"status":"unavailable"}""")
        assertEquals("unavailable", catalog.verify(request).body()!!.verdict)
        assertEquals(2, http.server.requestCount)
    }

    @Test
    fun binderCreationSendsTheRequiredFalseFlagAndRenameDoesNotOverwriteIt() = runTest {
        http.enqueue(201, """{"id":7,"name":"New","complete":false}""")
        val create = ca.cstjean.pokeledger.data.binders.remote.CreateBinderDto("New", null)
        assertEquals("7", binders.createBinder(create).body()!!.id)
        assertTrue(http.server.takeRequest().body!!.utf8().contains("\"complete\":false"))
        http.enqueue(200, """{"id":7,"name":"New","complete":true}""")
        http.enqueue(200, "[]")
        val update = ca.cstjean.pokeledger.data.binders.remote.UpdateBinderDto("New", null, 0)
        assertTrue(binders.updateBinder("7", update).isSuccessful)
        val rename = http.server.takeRequest()
        assertEquals("PUT", rename.method)
        assertFalse(rename.body!!.utf8().contains("complete"))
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
    fun aChangedSessionInterruptsPaginationBeforeItsNextRequest() = runTest {
        var current = true
        var requests = 0
        try {
            ca.cstjean.pokeledger.data.common.readCorePages(isCurrent = { current }) {
                requests++
                current = false
                listOf("old account") to 2
            }
            throw AssertionError("Expected cancellation")
        } catch (_: kotlinx.coroutines.CancellationException) {
            assertEquals(1, requests)
        }
    }

    @Test
    fun realServicesDoNotPersistTheInventoryInTheSimulatedStore() = runTest {
        val remote = retrofit.create<InventoryApi>()
        val real = CoreV1InventoryApi(remote, remote, simulation.server, retrofit.create())
        val before = simulation.storage.read()
        http.enqueue(200, page(item(), 1))
        assertEquals(1, real.listItems(1, 10).body()!!.items.size)
        assertEquals(before, simulation.storage.read())
    }

    @Test
    fun simulatedSetGoalsAcceptRealCatalogIdsAndQuantities() = runTest {
        val goals = ca.cstjean.pokeledger.data.goals.mock.ConnectedMockGoalsApi(
            ca.cstjean.pokeledger.data.goals.mock.MockGoalsApi(http.json, simulation.server, 0),
            catalog,
            inventory,
            simulation.server
        )
        http.enqueue(200, page("", 0))
        http.enqueue(200, page(card.replace("c1", "real-card").replace("sv3pt5", "real-set"), 1))
        val result = goals.createGoal(
            ca.cstjean.pokeledger.data.goals.remote.GoalCreateRequestDto(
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
}
