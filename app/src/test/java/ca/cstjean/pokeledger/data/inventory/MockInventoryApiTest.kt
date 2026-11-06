package ca.cstjean.pokeledger.data.inventory

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.ChangeFinishRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.LocalCardRequestDto
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The simulated inventory answers like docs/api/inventory.md, for the signed-in account. */
class MockInventoryApiTest {
    private val test = TestServer(TestServer::emptySeed)
    private val api = MockInventoryApi(test.json, test.server, latencyMillis = 0)

    private fun add(cardId: String, finish: String, quantity: Int = 1) =
        AddItemRequestDto(cardId, finish, quantity)

    @Test
    fun theDefaultLatencyConstructor_exists() {
        MockInventoryApi(test.json, test.server)
    }

    @Test
    fun withoutSession_everyRouteAnswers401() = runTest {
        test.token = null

        assertEquals(401, api.listItems(1, 10).code())
        assertEquals(401, api.addItem(add("sv3pt5-133", "normal")).code())
        assertEquals(401, api.changeFinish("x", ChangeFinishRequestDto("holo")).code())
        val local = LocalCardRequestDto("X", supertype = "Pokémon", verificationId = id("X"))
        assertEquals(401, api.createLocalCard(local).code())
    }

    @Test
    fun additions_accumulatePerCardAndFinish() = runTest {
        test.signIn()

        val first = api.addItem(add("sv3pt5-133", "holo", 2))
        val second = api.addItem(add("sv3pt5-133", "holo", 3))
        api.addItem(add("sv3pt5-133", "normal", 1))

        assertEquals(201, first.code())
        assertEquals(200, second.code())
        assertEquals(5, second.body()!!.quantity)
        assertEquals(2, api.listItems(1, 10).body()!!.total)
    }

    @Test
    fun invalidAdditions_changeNothing() = runTest {
        test.signIn()

        assertEquals(404, api.addItem(add("nope", "normal")).code())
        assertEquals(400, api.addItem(add("sv3pt5-133", "normal", 0)).code())
        assertEquals(400, api.addItem(add("sv3pt5-133", "promo")).code())
        assertEquals(400, api.addItem(add("sv3pt5-151", "normal")).code())
        assertEquals(0, api.listItems(1, 10).body()!!.total)
    }

    @Test
    fun aTotalBeyondTheLargestQuantity_isRefused() = runTest {
        test.signIn()
        api.addItem(add("sv3pt5-133", "normal", Int.MAX_VALUE))

        assertEquals(409, api.addItem(add("sv3pt5-133", "normal", 1)).code())
    }

    @Test
    fun scenarioCards_failLikeTheirName() = runTest {
        test.signIn()

        assertEquals(500, api.addItem(add(MockCatalogData.CARD_SERVER_ERROR, "normal")).code())
        assertEquals(429, api.addItem(add(MockCatalogData.CARD_TOO_MANY_REQUESTS, "normal")).code())
        assertEquals(401, api.addItem(add(MockCatalogData.CARD_UNAUTHORIZED, "normal")).code())
        val offline = runCatching { api.addItem(add(MockCatalogData.CARD_OFFLINE, "normal")) }
        assertTrue(offline.exceptionOrNull() is IOException)
    }

    @Test
    fun changingAFinish_movesOrMergesWithoutLosingCopies() = runTest {
        test.signIn()
        val holo = api.addItem(add("sv3pt5-133", "holo", 1)).body()!!
        api.addItem(add("sv3pt5-133", "reverse", 4))
        val vaporeon = api.addItem(add("sv3pt5-134", "normal", 2)).body()!!

        val same = api.changeFinish(holo.id, ChangeFinishRequestDto("holo")).body()!!
        val moved = api.changeFinish(vaporeon.id, ChangeFinishRequestDto("reverse")).body()!!
        val merged = api.changeFinish(holo.id, ChangeFinishRequestDto("reverse")).body()!!

        assertEquals(1, same.quantity)
        assertEquals(vaporeon.id, moved.id)
        assertEquals(5, merged.quantity)
        assertEquals(2, api.listItems(1, 10).body()!!.total)
    }

    @Test
    fun aMergeBeyondTheLargestQuantity_isRefusedAndKeepsBoth() = runTest {
        test.signIn()
        val holo = api.addItem(add("sv3pt5-133", "holo", Int.MAX_VALUE)).body()!!
        api.addItem(add("sv3pt5-133", "reverse", 1))

        assertEquals(409, api.changeFinish(holo.id, ChangeFinishRequestDto("reverse")).code())
        assertEquals(2, api.listItems(1, 10).body()!!.total)
    }

    @Test
    fun invalidFinishChanges_areRefused() = runTest {
        test.signIn()
        val mew = api.addItem(add("sv3pt5-151", "holo")).body()!!

        assertEquals(404, api.changeFinish("nope", ChangeFinishRequestDto("holo")).code())
        assertEquals(400, api.changeFinish(mew.id, ChangeFinishRequestDto("promo")).code())
        assertEquals(400, api.changeFinish(mew.id, ChangeFinishRequestDto("normal")).code())
    }

    @Test
    fun theList_isFilteredSortedAndPaged() = runTest {
        test.signIn()
        api.addItem(add("sv3pt5-134", "normal"))
        api.addItem(add("sv3pt5-133", "holo"))
        api.addItem(add("sv3pt5-133", "normal"))
        api.addItem(add("sv8pt5-34", "holo"))

        val all = api.listItems(1, 10).body()!!
        assertEquals(listOf("Eevee", "Eevee", "Espeon", "Vaporeon"), all.items.map { it.card.name })
        assertEquals(listOf("holo", "normal"), all.items.take(2).map { it.finish })
        assertEquals(2, api.listItems(1, 10, name = " eev").body()!!.total)
        assertEquals(1, api.listItems(1, 10, setId = "sv8pt5").body()!!.total)
        assertEquals(1, api.listItems(1, 10, rarity = "uncommon").body()!!.total)
        assertEquals(2, api.listItems(1, 10, finish = "holo").body()!!.total)
        assertEquals(2, api.listItems(1, 10, cardId = "sv3pt5-133").body()!!.total)
        val second = api.listItems(2, 3).body()!!
        assertEquals(listOf("Vaporeon"), second.items.map { it.card.name })
        assertTrue(api.listItems(9, 3).body()!!.items.isEmpty())
    }

    @Test
    fun personalCards_needTheVerificationAndBelongToTheAccount() = runTest {
        test.signIn()
        fun request(name: String, verification: String = id(name)) = LocalCardRequestDto(
            name = name,
            collectorNumber = " 12/99 ",
            supertype = "Energy",
            rarity = " ",
            verificationId = verification
        )

        assertEquals(409, api.createLocalCard(request("Mine", "other")).code())
        val card = api.createLocalCard(request("Mine")).body()!!
        assertEquals(201, api.addItem(add(card.id, "reverse")).code())

        assertEquals("12/99", card.number)
        assertNull(card.rarity)
        assertTrue(card.isLocal)
        test.signIn(MockSeed.ADMIN_ID)
        assertEquals(404, api.addItem(add(card.id, "reverse")).code())
    }

    @Test
    fun personalCardsWithBadFields_areRefused() = runTest {
        test.signIn()
        fun request(
            name: String = "X",
            supertype: String = "Pokémon",
            number: String? = null,
            rarity: String? = null
        ) = LocalCardRequestDto(name, number, supertype, rarity, id(name))

        assertEquals(400, api.createLocalCard(request(name = " ")).code())
        assertEquals(400, api.createLocalCard(request(name = "a".repeat(101))).code())
        assertEquals(400, api.createLocalCard(request(supertype = "Item")).code())
        assertEquals(400, api.createLocalCard(request(number = "1".repeat(21))).code())
        assertEquals(400, api.createLocalCard(request(rarity = "r".repeat(51))).code())
    }

    @Test
    fun theInventory_belongsToItsAccountAndSurvivesARestart() = runTest {
        test.signIn()
        api.addItem(add("sv3pt5-133", "holo"))

        test.signIn(MockSeed.ADMIN_ID)
        assertEquals(0, api.listItems(1, 10).body()!!.total)

        val restarted = TestServer(storage = test.storage)
        restarted.signIn()
        val again = MockInventoryApi(restarted.json, restarted.server, 0)
        assertEquals(1, again.listItems(1, 10).body()!!.total)
    }

    @Test
    fun theSeed_givesAshTheInventoryOfTheMockUp() = runTest {
        val seeded = TestServer()
        seeded.signIn()
        val items = MockInventoryApi(seeded.json, seeded.server, 0).listItems(1, 50).body()!!

        val eevee = items.items.filter { it.card.id == "sv3pt5-133" }
        assertEquals(setOf("holo", "normal"), eevee.map { it.finish }.toSet())
    }

    private fun id(name: String) = MockCatalogData.verificationIdFor(name)
}
