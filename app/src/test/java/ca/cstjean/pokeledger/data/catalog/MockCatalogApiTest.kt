package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.catalog.remote.CardCriteriaDto
import ca.cstjean.pokeledger.data.catalog.remote.CardVerificationDto
import ca.cstjean.pokeledger.di.NetworkModule
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The simulated catalog answers on the paths of Core, like docs/api/inventory.md. */
class MockCatalogApiTest {
    private val json = NetworkModule.json()
    private val api = MockCatalogApi(json, latencyMillis = 0)

    @Suppress("LongParameterList") // One parameter per filter of the route.
    private suspend fun names(
        name: String? = null,
        setId: String? = null,
        rarity: String? = null,
        supertype: String? = null,
        number: String? = null,
        pokedex: Int? = null,
        finish: String? = null
    ) = api.cards(name, setId, rarity, supertype, number, pokedex, finish, 1, 50)
        .body()!!.items.map { it.name }

    @Test
    fun theDefaultLatencyConstructor_exists() {
        MockCatalogApi(json)
    }

    @Test
    fun withoutCriteria_theWholeCatalogIsListed_withoutTheScenarioCards() = runTest {
        val all = names()

        assertEquals("Bulbasaur", all.first())
        assertTrue(all.none { it.contains("Test Card") })
        assertTrue(names("test").all { it.contains("Test Card") })
    }

    @Test
    fun theName_isRankedByRelevance() = runTest {
        assertEquals(listOf("Eevee", "Eevee ex", "Eevee"), names("eev"))
        // A word of the name starts with "ex", closest to the start first.
        assertEquals(listOf("Mew ex", "Eevee ex", "Umbreon ex", "Charizard ex"), names("ex"))
        assertEquals(
            listOf("Leafeon", "Sylveon"),
            names("eon").filter {
                it == "Leafeon" ||
                    it == "Sylveon"
            }
        )
    }

    @Test
    fun everyFilter_restrictsTheCards() = runTest {
        assertEquals(
            listOf("Leafeon", "Glaceon", "Espeon", "Sylveon", "Umbreon", "Eevee ex", "Umbreon ex"),
            names(setId = "sv8pt5")
        )
        assertEquals(listOf("Mew ex", "Eevee ex"), names(rarity = "double rare"))
        assertEquals(listOf("Energy Sticker", "Professor's Research"), names(supertype = "trainer"))
        assertEquals(listOf("Eevee"), names(number = "0133"))
        assertEquals(listOf("Eevee", "Eevee ex", "Eevee"), names(pokedex = 133))
        val holo = names(finish = "holo")
        assertTrue("Mew ex" in holo)
        assertTrue(listOf("Vaporeon", "Energy Sticker", "Basic Water Energy").none { it in holo })
    }

    @Test
    fun invalidRequests_areRefused() = runTest {
        assertEquals(400, api.cards(page = 0, pageSize = 10).code())
        assertEquals(400, api.cards(name = "a".repeat(101), page = 1, pageSize = 10).code())
        assertEquals(400, api.cards(setId = "nowhere", page = 1, pageSize = 10).code())
        assertEquals(
            403,
            api.cards(setId = MockCatalogData.SET_UNSUPPORTED, page = 1, pageSize = 10).code()
        )
    }

    @Test
    fun pages_followOneAnother_andAPageTooFarIsEmpty() = runTest {
        val first = api.cards(page = 1, pageSize = 10).body()!!
        val far = api.cards(page = 99, pageSize = 10).body()!!

        assertEquals(10, first.items.size)
        assertEquals(22, first.total)
        assertTrue(far.items.isEmpty())
    }

    @Test
    fun oneCard_andTheSets_areRead() = runTest {
        assertEquals("Eevee", api.card("sv3pt5-133").body()!!.name)
        assertEquals(165, api.card("sv3pt5-133").body()!!.printedTotal)
        assertEquals(404, api.card("nope").code())
        val sets = api.sets().body()!!.items
        // Most recent first (O1.1): equal dates by name, unknown dates last.
        assertEquals(
            listOf(
                MockCatalogData.SET_EMPTY,
                MockCatalogData.SET_PRISMATIC,
                MockCatalogData.SET_151,
                MockCatalogData.SET_SCARLET_VIOLET
            ),
            sets.take(4).map { it.id }
        )
        assertTrue(sets.drop(4).all { it.releaseDate == null })
        assertEquals(MockCatalogData.SET_151, api.sets(sort = "name_asc").body()!!.items.first().id)
        assertEquals(listOf("sv3pt5"), api.sets(name = "15").body()!!.items.map { it.id })
        assertTrue(sets.any { !it.supported })
    }

    @Test
    fun scenarioWords_failLikeTheirName() = runTest {
        assertEquals(500, api.cards(name = "servererror", page = 1, pageSize = 10).code())
        assertEquals(429, api.cards(name = "toomany", page = 1, pageSize = 10).code())
        assertEquals(401, api.cards(name = "unauthorized", page = 1, pageSize = 10).code())
        val offline = runCatching { api.cards(name = "offline", page = 1, pageSize = 10) }
        assertTrue(offline.exceptionOrNull() is IOException)
    }

    @Test
    fun theVerification_answersFoundAbsentOrUnavailable() = runTest {
        fun check(name: String, number: String = "133", setId: String = MockCatalogData.SET_151) =
            CardVerificationDto("card", CardCriteriaDto(setId, name, number))

        val found = api.verify(check("eevee", "0133")).body()!!
        assertEquals("found", found.status)
        assertEquals("sv3pt5-133", found.id)
        assertEquals("unavailable", api.verify(check("Unavailable")).body()!!.status)
        val absent = api.verify(check(" Pikachu des Alpes ")).body()!!
        assertEquals("absent", absent.status)
        assertNull(absent.id)
        assertEquals(400, api.verify(check(" ")).code())
        assertEquals(400, api.verify(check("a".repeat(101))).code())
        assertEquals(400, api.verify(check("X", number = " ")).code())
        assertEquals(400, api.verify(check("X", setId = " ")).code())
    }
}
