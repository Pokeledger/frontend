package ca.cstjean.pokeledger.data.inventory

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.StoredPossession
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.ChangeFinishRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.CollectionSummaryDto
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Filters, order, doubles and summary of the simulated inventory (docs/api/inventory.md), on the demo
 * account Ash: 18 copies of 10 cards, 7 doubles over 4 cards (Pikachu ×3, Jolteon ×2, Professor's
 * Research ×2, Basic Water Energy ×4), and Eevee in 1 normal + 1 holo, which is no double.
 */
class MockInventoryListingTest {
    private val test = TestServer()
    private val api = MockInventoryApi(test.json, test.server, latencyMillis = 0)

    @Suppress("LongParameterList") // The filters of the route.
    private suspend fun list(
        name: String? = null,
        setId: String? = null,
        finish: String? = null,
        pokedex: Int? = null,
        quantity: Int? = null,
        minQuantity: Int? = null,
        sort: String? = null,
        pageSize: Int = 50
    ): List<PossessionDto> {
        val response = api.listItems(
            page = 1,
            pageSize = pageSize,
            name = name,
            setId = setId,
            finish = finish,
            nationalPokedexNumber = pokedex,
            quantity = quantity,
            minQuantity = minQuantity,
            sort = sort
        )
        check(response.isSuccessful) { "HTTP ${response.code()}" }
        return checkNotNull(response.body()).items
    }

    private fun List<PossessionDto>.names() = map { "${it.card.name}/${it.finish}" }

    @Test
    fun everyPossession_carriesItsDoubles_perCardAndFinish() = runTest {
        test.signIn()

        val byKey = list().associateBy { "${it.card.id}/${it.finish}" }

        assertEquals(2, byKey.getValue("sv3pt5-25/normal").duplicates)
        assertEquals(0, byKey.getValue("sv3pt5-133/normal").duplicates)
        assertEquals(0, byKey.getValue("sv3pt5-133/holo").duplicates)
        assertEquals(3, byKey.getValue("sve-3/normal").duplicates)
    }

    @Test
    fun atLeastTwoCopies_listsTheDoubles_andNeverOneNormalPlusOneHolo() = runTest {
        test.signIn()

        val doubles = list(minQuantity = 2)

        assertEquals(
            listOf(
                "Basic Water Energy/normal",
                "Jolteon/normal",
                "Pikachu/normal",
                "Professor's Research/normal"
            ),
            doubles.names()
        )
        assertTrue(doubles.none { it.card.name == "Eevee" })
    }

    @Test
    fun theSummary_countsCopiesCardsAndDoubles_andFollowsTheFilters() = runTest {
        test.signIn()

        assertEquals(CollectionSummaryDto(18, 10, 7), api.summary().body())
        assertEquals(CollectionSummaryDto(11, 4, 7), api.summary(minQuantity = 2).body())
        assertEquals(
            CollectionSummaryDto(5, 2, 3),
            api.summary(setId = MockCatalogData.SET_151, minQuantity = 2).body()
        )
    }

    @Test
    fun anExactQuantity_isPerPossession() = runTest {
        test.signIn()

        assertEquals(listOf("Pikachu/normal"), list(quantity = 3).names())
        // Eevee is 2 copies in total, but 1 per finish.
        assertTrue(list(quantity = 2).none { it.card.name == "Eevee" })
    }

    @Test
    fun aPokedexNumber_findsEveryFinishOfTheSpecies() = runTest {
        test.signIn()

        assertEquals(listOf("Eevee/normal", "Eevee/holo"), list(pokedex = 133).names())
        assertTrue(list(pokedex = 150).isEmpty())
    }

    @Test
    fun theFilters_combine() = runTest {
        test.signIn()

        assertEquals(
            listOf("Jolteon/normal", "Pikachu/normal"),
            list(setId = MockCatalogData.SET_151, finish = "normal", minQuantity = 2).names()
        )
        assertEquals(listOf("Eevee/holo"), list(name = "eev", finish = "holo").names())
    }

    @Test
    fun theDefaultOrder_isByName_withTheFinishesOfACardTogether() = runTest {
        test.signIn()

        val names = list().map { it.card.name }

        assertEquals(names.sortedBy { it.lowercase() }, names)
        assertEquals(list(sort = "name"), list())
    }

    @Test
    fun theSetOrder_isExtensionThenNumber_withoutNumberLast() = runTest {
        test.signIn()

        assertEquals(
            listOf(
                "sv3pt5-1/normal",
                "sv3pt5-25/normal",
                "sv3pt5-133/normal",
                "sv3pt5-133/holo",
                "sv3pt5-134/normal",
                "sv3pt5-135/normal",
                "sv3pt5-136/reverse",
                "sv8pt5-11/normal",
                "sv8pt5-34/holo",
                "sv1-189/normal",
                "sve-3/normal"
            ),
            list(sort = "set").map { "${it.card.id}/${it.finish}" }
        )
    }

    @Test
    fun personalCards_comeAfterTheExtensions() = runTest {
        test.signIn()
        test.server.transaction { state ->
            val data = state.dataOf(MockSeed.ASH_ID)
            data.localCards += MockCatalogData.find("sv3pt5-1")!!.copy(
                id = "mine",
                name = "Aaa",
                setId = null,
                setName = null,
                isLocal = true
            )
            data.possessions += StoredPossession("legacy", "mine", "normal", 1)
        }

        assertEquals("mine", list(sort = "set").last().card.id)
        assertEquals("mine", list(sort = "name").first().card.id)
    }

    @Test
    fun theOrder_holdsAcrossPages() = runTest {
        test.signIn()
        val all = list(sort = "set")

        val pages = (1..3).flatMap { page ->
            api.listItems(page, 4, sort = "set").body()!!.items
        }

        assertEquals(all, pages)
    }

    @Test
    fun afterAChange_theListShowsTheNewValues() = runTest {
        test.signIn()
        api.addItem(AddItemRequestDto("sv3pt5-133", "holo", 2))

        val eevee = list(pokedex = 133).first { it.finish == "holo" }
        assertEquals(3, eevee.quantity)
        assertEquals(2, eevee.duplicates)

        // Merging the normal copy into the holo one: 4 holo, 3 doubles.
        val normal = list(pokedex = 133).first { it.finish == "normal" }
        api.changeFinish(normal.id, ChangeFinishRequestDto("holo"))
        assertEquals(listOf(4 to 3), list(pokedex = 133).map { it.quantity to it.duplicates })
    }

    @Test
    fun afterARemovalOrAQuantityEdit_theDoublesAndTheSummaryFollow() = runTest {
        test.signIn()
        val pikachu = list(name = "pikachu").single()
        val energy = list(name = "water").single()

        api.removeItem(pikachu.id)
        api.changeFinish(energy.id, ChangeFinishRequestDto("normal", quantity = 1))

        assertEquals(
            listOf("Jolteon/normal", "Professor's Research/normal"),
            list(minQuantity = 2).names()
        )
        assertEquals(CollectionSummaryDto(4, 2, 2), api.summary(minQuantity = 2).body())
    }

    @Test
    fun invalidCriteria_areRefusedWith400() = runTest {
        test.signIn()

        assertEquals(400, api.listItems(1, 10, quantity = 0).code())
        assertEquals(400, api.listItems(1, 10, minQuantity = -1).code())
        assertEquals(400, api.listItems(1, 10, nationalPokedexNumber = 0).code())
        assertEquals(400, api.listItems(1, 10, nationalPokedexNumber = 1026).code())
        assertEquals(400, api.listItems(1, 10, finish = "promo").code())
        assertEquals(400, api.listItems(1, 10, sort = "price").code())
        assertEquals(400, api.listItems(1, 10, name = "x".repeat(101)).code())
        assertEquals(400, api.listItems(0, 10).code())
        assertEquals(400, api.summary(quantity = 0).code())
    }

    @Test
    fun theAdminAccount_hasAnEmptyCollection_whichIsNotAnError() = runTest {
        test.signIn(MockSeed.ADMIN_ID)

        val page = api.listItems(1, 10).body()!!
        assertEquals(0, page.total)
        assertTrue(page.items.isEmpty())
        assertEquals(CollectionSummaryDto(0, 0, 0), api.summary().body())
    }

    @Test
    fun theScenarioNames_simulateTheFailures() = runTest {
        test.signIn()

        val offline = runCatching { api.listItems(1, 10, name = "offline") }.exceptionOrNull()
        assertTrue(offline is IOException)
        assertEquals(500, api.listItems(1, 10, name = "servererror").code())
        // The scenario name is read as the search field sends it: trimmed, without regard to case.
        assertEquals(500, api.listItems(1, 10, name = " ServerError ").code())
        assertEquals(429, api.summary(name = "toomany").code())
        assertEquals(401, api.listItems(1, 10, name = "unauthorized").code())
    }

    @Test
    fun withoutSession_theSummaryAnswers401() = runTest {
        test.token = null

        assertEquals(401, api.summary().code())
    }

    @Test
    fun withoutSession_theScenarioNamesAndInvalidCriteriaAnswer401() = runTest {
        test.token = null

        assertEquals(401, api.listItems(1, 10, name = "servererror").code())
        assertEquals(401, api.listItems(1, 10, name = "offline").code())
        assertEquals(401, api.summary(quantity = 0).code())
    }

    @Test
    fun aLastPageBeyondTheEnd_isEmpty() = runTest {
        test.signIn()

        val page = api.listItems(5, 10).body()!!
        assertTrue(page.items.isEmpty())
        assertEquals(11, page.total)
    }
}
