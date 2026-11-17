package ca.cstjean.pokeledger.data.catalog

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.catalog.MatchQuery
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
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

/** The scan match (`GET /catalog/cards/match`), through the real HTTP stack and through the mock. */
// Robolectric: failures go through ApiCaller, which logs with android.util.Log.
@RunWith(AndroidJUnit4::class)
class MatchCatalogTest {
    private val http = CoreHttpTestSupport()
    private val real get() = CatalogRepositoryImpl(
        http.retrofit().create<CatalogApi>(),
        ApiCaller(http.json)
    )

    /** As the app wires it with `pokeledger.mock.scan=false`: Core answers the scan. */
    private val wired get() = http.retrofit().create<CatalogApi>().let { remote ->
        CatalogRepositoryImpl(
            CoreV1CatalogApi(remote, remote, TestServer(seed = TestServer::emptySeed).server),
            ApiCaller(http.json)
        )
    }
    private val json = NetworkModule.json()
    private val mock =
        CatalogRepositoryImpl(MockCatalogApi(json, latencyMillis = 0), ApiCaller(json))

    @Before
    fun setUp() = http.start()

    @After
    fun tearDown() = http.close()

    private suspend fun mockMatch(query: MatchQuery, page: Int = 1) =
        (mock.match(query, page) as SearchResult.Success).cards

    // --- Real HTTP: the contract of docs/api/inventory.md ---

    @Test
    fun match_sendsWhatWasRead_asQueryParameters_ofTheGetRoute() = runTest {
        http.enqueue(
            200,
            """{"items":[${CoreHttpTestSupport.CARD}],"page":1,"pageSize":10,"total":1}"""
        )

        val page = (
            real.match(
                MatchQuery(" Eevee ", "133/165", 133),
                1
            ) as SearchResult.Success
            ).cards

        val request = http.server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/catalog/cards/match", request.url.encodedPath)
        assertEquals("Eevee", request.url.queryParameter("name"))
        assertEquals("133/165", request.url.queryParameter("collectorNumber"))
        assertEquals("133", request.url.queryParameter("pokedexNumber"))
        assertEquals("1", request.url.queryParameter("page"))
        assertEquals("10", request.url.queryParameter("pageSize"))
        assertEquals(0L, request.bodySize)
        assertEquals("c1", page.items.single().id)
    }

    @Test
    fun match_doesNotSendBlankFields() = runTest {
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")

        real.match(MatchQuery(name = "  ", collectorNumber = "", pokedexNumber = 25), 1)

        val url = http.server.takeRequest().url
        assertEquals(setOf("pokedexNumber", "page", "pageSize"), url.queryParameterNames)
        assertEquals("25", url.queryParameter("pokedexNumber"))
    }

    @Test
    fun core_leavesOutWhatItWouldRefuse_insteadOfFailingTheScan() = runTest {
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")

        // Core takes `number/total` in digits only and a Pokédex number from 1 to 1500 (400 otherwise).
        wired.match(MatchQuery("Pikachu", collectorNumber = "TG05/TG30", pokedexNumber = 0), 1)

        val url = http.server.takeRequest().url
        assertEquals("/catalog/cards/match", url.encodedPath)
        assertEquals(setOf("name", "page", "pageSize"), url.queryParameterNames)
    }

    @Test
    fun match_removesSpacesInTheCollectorNumber() = runTest {
        http.enqueue(200, """{"items":[],"page":1,"pageSize":10,"total":0}""")

        wired.match(MatchQuery(collectorNumber = " 25 / 165 "), 1)

        assertEquals("25/165", http.server.takeRequest().url.queryParameter("collectorNumber"))
    }

    @Test
    fun core_withOnlyCriteriaItWouldRefuse_isAskedNothing() = runTest {
        val result =
            wired.match(MatchQuery(collectorNumber = "SV001/SV122", pokedexNumber = 2000), 1)

        assertEquals(0, http.server.requestCount)
        assertTrue((result as SearchResult.Success).cards.items.isEmpty())
    }

    @Test
    fun simulation_stillRanksWithACollectorNumberWithLetters() = runTest {
        val simulated = MockCatalogApi(json, latencyMillis = 0)
        var sent: String? = null
        val api = object : CatalogApi by simulated {
            override suspend fun matchCards(
                name: String?,
                collectorNumber: String?,
                pokedexNumber: Int?,
                page: Int,
                pageSize: Int
            ) = simulated.matchCards(name, collectorNumber, pokedexNumber, page, pageSize)
                .also { sent = collectorNumber }
        }

        // Only the real route leaves it out: the simulated ranking keeps using it.
        val result = CatalogRepositoryImpl(api, ApiCaller(json))
            .match(MatchQuery("Pikachu", collectorNumber = "TG 05/TG30"), 1)

        assertTrue(result is SearchResult.Success)
        assertEquals("TG05/TG30", sent)
    }

    @Test
    fun match_mapsTheImageAndThePokedexNumber_andDropsAnInsecureImage() = runTest {
        http.enqueue(
            200,
            """{"items":[
                {"id":"a","name":"A","supertype":"Pokémon","imageSmall":"https://img.example/a.png","nationalPokedexNumbers":[133]},
                {"id":"b","name":"B","supertype":"Pokémon","imageSmall":"http://img.example/b.png"},
                {"id":"c","name":"C","supertype":"Pokémon"}
            ],"page":1,"pageSize":10,"total":3}"""
        )

        val items = (real.match(MatchQuery("A"), 1) as SearchResult.Success).cards.items

        assertEquals("https://img.example/a.png", items[0].imageUrl)
        assertEquals(listOf(133), items[0].pokedexNumbers)
        assertNull(items[1].imageUrl)
        assertNull(items[2].imageUrl)
        assertTrue(items[2].pokedexNumbers.isEmpty())
    }

    @Test
    fun match_sortsTheFailures() = runTest {
        http.enqueue(401, """{"statusCode":401,"code":"UNAUTHORIZED","message":"x"}""")
        http.enqueue(429, """{"statusCode":429,"code":"TOO_MANY_REQUESTS","message":"x"}""")
        http.enqueueError(400, "VALIDATION_FAILED", "name" to "REQUIRED")
        http.enqueue(500, "oops")

        fun failure(result: SearchResult) = (result as SearchResult.Failed).failure
        val query = MatchQuery("Eevee")

        assertEquals(RequestFailure.SESSION_EXPIRED, failure(real.match(query, 1)))
        assertEquals(RequestFailure.TOO_MANY_REQUESTS, failure(real.match(query, 1)))
        assertEquals(RequestFailure.SERVER, failure(real.match(query, 1)))
        assertEquals(RequestFailure.SERVER, failure(real.match(query, 1)))
    }

    // --- Mock: same contract ---

    @Test
    fun mock_theNationalPokedexNumber_comesFirst() = runTest {
        // The name is wrong but the Pokédex number is right: the number is the priority key.
        val items = mockMatch(MatchQuery("Vaporeon", pokedexNumber = 133)).items

        assertEquals(listOf("Eevee", "Eevee", "Eevee ex", "Vaporeon"), items.map { it.name })
        assertEquals(listOf(133), items.first().pokedexNumbers)
    }

    @Test
    fun mock_aHugePageNumber_givesAnEmptyPage_withoutOverflowing() = runTest {
        val page = mockMatch(MatchQuery("Eevee"), Int.MAX_VALUE - 1)

        assertTrue(page.items.isEmpty())
    }

    @Test
    fun mock_aNameAlone_findsTheCard_evenWithExtraOrMissingWords() = runTest {
        assertEquals("Vaporeon", mockMatch(MatchQuery("vaporeon")).items.single().name)
        assertEquals("Charizard ex", mockMatch(MatchQuery("Charizard")).items.single().name)
        assertEquals("Charizard ex", mockMatch(MatchQuery("Charizard ex")).items.single().name)
        assertEquals(
            "Basic Water Energy",
            mockMatch(MatchQuery("Basic Water Energy")).items.single().name
        )
    }

    @Test
    fun mock_theSameCollectorNumber_comesBeforeOtherPrintings() = runTest {
        val items = mockMatch(MatchQuery("Pikachu", collectorNumber = "025/165")).items

        assertEquals("025/165", items.first().collectorNumber)
    }

    @Test
    fun mock_aNameWithManyVariants_isCutAtTenWithMoreAfter() = runTest {
        val first = mockMatch(MatchQuery("Pikachu"))
        val second = mockMatch(MatchQuery("Pikachu"), page = 2)

        assertEquals(10, first.items.size)
        assertTrue(first.hasMore)
        assertEquals(2, second.items.size)
        assertFalse(second.hasMore)
        assertEquals(12, first.total)
        assertEquals(12, (first.items + second.items).map { it.id }.distinct().size)
    }

    @Test
    fun mock_unknownCard_givesAnEmptyPage_notAnError() = runTest {
        val page = mockMatch(MatchQuery("Missingno"))

        assertTrue(page.items.isEmpty())
        assertEquals(0, page.total)
        assertFalse(page.hasMore)
    }

    @Test
    fun mock_aCollectorNumberAlone_isAccepted() = runTest {
        val api = MockCatalogApi(json, latencyMillis = 0)
        assertEquals(
            200,
            api.matchCards(collectorNumber = "133/165", page = 1, pageSize = 10).code()
        )
        assertEquals("Eevee", mockMatch(MatchQuery(collectorNumber = "133/165")).items.first().name)
    }

    @Test
    fun mock_answersLikeCore_forMissingCriteriaOrAPokedexNumberOutOfRange() = runTest {
        val api = MockCatalogApi(json, latencyMillis = 0)

        val empty = api.matchCards(page = 1, pageSize = 10)
        assertEquals(200, empty.code())
        assertEquals(0, empty.body()!!.total)
        assertEquals(400, api.matchCards(pokedexNumber = 1501, page = 1, pageSize = 10).code())
    }

    @Test
    fun mock_scenarioNames_giveTheSimulatedFailures() = runTest {
        suspend fun failure(name: String) =
            (mock.match(MatchQuery(name), 1) as SearchResult.Failed).failure

        assertEquals(RequestFailure.NETWORK, failure("offline"))
        assertEquals(RequestFailure.SERVER, failure("servererror"))
        assertEquals(RequestFailure.TOO_MANY_REQUESTS, failure("toomany"))
        assertEquals(RequestFailure.SESSION_EXPIRED, failure("unauthorized"))
    }

    @Test
    fun match_withoutNameNorPokedexNumber_asksNothing_andFindsNoCard() = runTest {
        val result = real.match(MatchQuery(name = "  "), 1)

        // No request: the service would refuse it, and that is no server error but no correspondence.
        assertEquals(0, http.server.requestCount)
        assertTrue((result as SearchResult.Success).cards.items.isEmpty())
    }
}
