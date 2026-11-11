package ca.cstjean.pokeledger.data.inventory

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.StoredGoal
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.goals.mock.MockGoalsApi
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.data.inventory.mock.InMemoryMockPhotoFiles
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.ChangeFinishRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.LocalCardRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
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
        MockInventoryApi(test.json, test.server, InMemoryMockPhotoFiles())
    }

    @Test
    fun withoutSession_everyRouteAnswers401() = runTest {
        test.token = null

        assertEquals(401, api.listItems(1, 10).code())
        assertEquals(401, api.addItem(add("sv3pt5-133", "normal")).code())
        assertEquals(401, api.changeFinish("x", ChangeFinishRequestDto("holo")).code())
        assertEquals(401, api.removeItem("x").code())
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
        assertEquals(listOf("normal", "holo"), all.items.take(2).map { it.finish })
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

    @Test
    fun editing_replacesQuantityBeforeMergingIntoTheOwnedFinish() = runTest {
        test.signIn()
        val source = api.addItem(add("sv3pt5-133", "holo", 2)).body()!!
        val target = api.addItem(add("sv3pt5-133", "normal", 3)).body()!!
        assertEquals(400, api.changeFinish(source.id, ChangeFinishRequestDto("normal", 0)).code())
        val merged = api.changeFinish(source.id, ChangeFinishRequestDto("normal", 8)).body()!!
        assertEquals(target.id, merged.id)
        assertEquals(11, merged.quantity)
        assertEquals(listOf(merged), api.listItems(1, 10).body()!!.items)
        assertEquals(
            12000,
            api.changeFinish(merged.id, ChangeFinishRequestDto("normal", 12000)).body()!!.quantity
        )
    }

    @Test
    fun invalidFinishAndOverflow_leaveBothPossessionsUntouched() = runTest {
        test.signIn()
        val source = api.addItem(add("sv3pt5-133", "normal", 2)).body()!!
        api.addItem(add("sv3pt5-133", "holo", Int.MAX_VALUE))
        val before = api.listItems(1, 10).body()!!.items
        assertEquals(400, api.changeFinish(source.id, ChangeFinishRequestDto("promo", 1)).code())
        assertEquals(409, api.changeFinish(source.id, ChangeFinishRequestDto("holo", 1)).code())
        assertEquals(before, api.listItems(1, 10).body()!!.items)
    }

    @Test
    fun removing_deletesOnlyTheSelectedFinishAndReportsAnAbsentItem() = runTest {
        test.signIn()
        val source = api.addItem(add("sv3pt5-133", "normal", 2)).body()!!
        val other = api.addItem(add("sv3pt5-133", "holo", 3)).body()!!
        assertEquals(source.id, api.removeItem(source.id).body()!!.id)
        assertEquals(listOf(other), api.listItems(1, 10).body()!!.items)
        assertEquals(404, api.removeItem(source.id).code())
        assertEquals(404, api.changeFinish(source.id, ChangeFinishRequestDto("holo", 1)).code())
        assertEquals(200, api.removeItem(other.id).code())
        assertTrue(api.listItems(1, 10).body()!!.items.isEmpty())
    }

    private suspend fun scenario(name: String): PossessionDto {
        val card = api.createLocalCard(
            LocalCardRequestDto(name, supertype = "Pokémon", verificationId = id(name))
        ).body()!!
        return api.addItem(add(card.id, "normal", 2)).body()!!
    }

    @Test
    fun serverAndNetworkFailures_saveAndRemoveNothing() = runTest {
        test.signIn()
        val server = scenario("inventory-servererror")
        assertEquals(500, api.changeFinish(server.id, ChangeFinishRequestDto("holo", 8)).code())
        assertEquals(500, api.removeItem(server.id).code())
        val offline = scenario("inventory-offline")
        assertTrue(
            runCatching { api.changeFinish(offline.id, ChangeFinishRequestDto("holo", 8)) }
                .exceptionOrNull() is IOException
        )
        assertTrue(runCatching { api.removeItem(offline.id) }.exceptionOrNull() is IOException)
        assertEquals(setOf(server, offline), api.listItems(1, 10).body()!!.items.toSet())
    }

    @Test
    fun missingScenario_simulatesAnExternalRemoval() = runTest {
        test.signIn()
        val editing = scenario("inventory-missing")
        assertEquals(404, api.changeFinish(editing.id, ChangeFinishRequestDto("holo", 8)).code())
        assertTrue(api.listItems(1, 10).body()!!.items.isEmpty())
        val removing = scenario("inventory-missing")
        assertEquals(404, api.removeItem(removing.id).code())
        assertTrue(api.listItems(1, 10).body()!!.items.isEmpty())
    }

    @Test
    fun mutations_belongToTheAccountAndSurviveARestart() = runTest {
        test.signIn()
        val source = api.addItem(add("sv3pt5-133", "normal", 2)).body()!!
        test.signIn(MockSeed.ADMIN_ID)
        assertEquals(404, api.changeFinish(source.id, ChangeFinishRequestDto("holo", 8)).code())
        assertEquals(404, api.removeItem(source.id).code())
        test.signIn()
        api.changeFinish(source.id, ChangeFinishRequestDto("normal", 8))
        val restarted = TestServer(storage = test.storage)
        restarted.signIn()
        val again = MockInventoryApi(restarted.json, restarted.server, 0)
        assertEquals(8, again.listItems(1, 10).body()!!.items.single().quantity)
        again.removeItem(source.id)
        val last = TestServer(storage = test.storage)
        last.signIn()
        assertTrue(
            MockInventoryApi(last.json, last.server, 0).listItems(1, 10).body()!!.items.isEmpty()
        )
    }

    @Test
    fun removingTheLastPossession_preservesGoalTargetsAndRecalculatesWishlist() = runTest {
        test.signIn()
        test.server.asUser {
            it.goals += StoredGoal(
                "g1",
                "Wanted Eevee",
                "custom",
                null,
                listOf(TargetRequestDto("sv3pt5-133", 2, "high"))
            )
        }
        val goals = MockGoalsApi(test.json, test.server, 0)
        val source = api.addItem(add("sv3pt5-133", "normal", 2)).body()!!
        assertTrue(goals.missingCards().body()!!.items.isEmpty())
        api.changeFinish(source.id, ChangeFinishRequestDto("holo", 1))
        assertEquals(1, goals.missingCards().body()!!.items.single().missing)
        api.removeItem(source.id)
        assertEquals(2, goals.missingCards().body()!!.items.single().missing)
        assertEquals(1, goals.getGoal("g1").body()!!.targets.size)
        assertEquals(1, goals.listGoals().body()!!.items.size)
    }

    private fun id(name: String) = MockCatalogData.verificationIdFor(name)

    private suspend fun names(sort: String?) =
        api.listItems(1, 50, sort = sort).body()!!.items.map { "${it.card.name}/${it.finish}" }

    // Six cards over two extensions and the personal ones, to tell the sorts apart.
    private suspend fun stock() {
        test.signIn()
        api.addItem(add("sv3pt5-134", "normal", 1)) // Vaporeon, Uncommon, 151 n° 134
        api.addItem(add("sv3pt5-133", "holo", 1)) // Eevee, Common, 151 n° 133
        api.addItem(add("sv3pt5-133", "normal", 4)) // five Eevee in all
        api.addItem(add("sv8pt5-11", "normal", 2)) // Leafeon, Rare, Prismatic Evolutions n° 011
        api.addItem(add("sv3pt5-199", "holo", 1)) // Charizard ex, Special Illustration Rare
        val name = "Pikachu des Alpes"
        val mine = LocalCardRequestDto(name, supertype = "Pokémon", verificationId = id(name))
        api.addItem(add(api.createLocalCard(mine).body()!!.id, "normal", 1))
    }

    @Test
    fun withoutASort_theCardsAreByName() = runTest {
        stock()

        val byName = listOf(
            "Charizard ex/holo",
            "Eevee/normal",
            "Eevee/holo",
            "Leafeon/normal",
            "Pikachu des Alpes/normal",
            "Vaporeon/normal"
        )
        assertEquals(byName, names(null))
        assertEquals(byName, names("name"))
    }

    @Test
    fun theSetSort_groupsByExtensionThenNumber_withThePersonalCardsLast() = runTest {
        stock()

        assertEquals(
            listOf(
                "Eevee/normal",
                "Eevee/holo",
                "Vaporeon/normal",
                "Charizard ex/holo",
                "Leafeon/normal",
                "Pikachu des Alpes/normal"
            ),
            names("set")
        )
    }

    @Test
    fun theRaritySort_putsTheRarestFirst_andAnUnknownRarityLast() = runTest {
        stock()

        assertEquals(
            listOf(
                "Charizard ex/holo",
                "Leafeon/normal",
                "Vaporeon/normal",
                "Eevee/normal",
                "Eevee/holo",
                "Pikachu des Alpes/normal"
            ),
            names("rarity")
        )
    }

    @Test
    fun theQuantitySort_putsTheMostCopiesFirst_allFinishesOfACardAdded() = runTest {
        stock()

        assertEquals(
            listOf(
                "Eevee/normal",
                "Eevee/holo",
                "Leafeon/normal",
                "Charizard ex/holo",
                "Pikachu des Alpes/normal",
                "Vaporeon/normal"
            ),
            names("quantity")
        )
    }

    // The 151 extension of the simulated catalog has eleven cards: more than a row shows.
    private suspend fun ownWholeSet151() {
        // Mew ex and Charizard ex only exist in holo.
        listOf("1", "4", "7", "25", "133", "134", "135", "136", "159").forEach {
            api.addItem(add("sv3pt5-$it", "normal"))
        }
        listOf("151", "199").forEach { api.addItem(add("sv3pt5-$it", "holo")) }
    }

    @Test
    fun sets_withoutSession_answers401() = runTest {
        test.token = null

        assertEquals(401, api.listSets(1, 10).code())
    }

    @Test
    fun sets_listsEachExtensionOnce_byName_withThePersonalCardsLast_andTheirCardsByNumber() =
        runTest {
            stock()

            val page = api.listSets(1, 10).body()!!

            assertEquals(listOf("151", "Prismatic Evolutions", null), page.items.map { it.setName })
            assertEquals(listOf("sv3pt5", "sv8pt5", null), page.items.map { it.setId })
            assertEquals(3, page.total)
            assertEquals(listOf(3, 1, 1), page.items.map { it.cardCount })
            // By number, the finishes of a card together.
            assertEquals(
                listOf("Eevee/normal", "Eevee/holo", "Vaporeon/normal", "Charizard ex/holo"),
                page.items[0].items.map { "${it.card.name}/${it.finish}" }
            )
        }

    @Test
    fun sets_canBeOrderedByTheNumberOfCardsOwned_mostOrFewestFirst_thenByName() = runTest {
        stock()

        val most = api.listSets(1, 10, sort = "cards").body()!!.items.map { it.setName }
        val fewest = api.listSets(1, 10, sort = "cards_asc").body()!!.items.map { it.setName }

        // 151 has 3 cards, the others 1 each (the personal cards, without a name, come last on a tie).
        assertEquals(listOf("151", "Prismatic Evolutions", null), most)
        assertEquals(listOf("Prismatic Evolutions", null, "151"), fewest)
        assertEquals(400, api.listSets(1, 10, sort = "weird").code())
    }

    @Test
    fun sets_showsAtMostTenCardsOfAnExtension_butCountsThemAll() = runTest {
        test.signIn()
        ownWholeSet151()

        val shelf = api.listSets(1, 10).body()!!.items.single()

        assertEquals(11, shelf.cardCount)
        assertEquals(10, shelf.items.map { it.card.id }.distinct().size)
        assertEquals(
            listOf("Bulbasaur", "Charmander", "Squirtle", "Pikachu"),
            shelf.items.take(4).map {
                it.card.name
            }
        )
    }

    @Test
    fun sets_areNarrowedByTheNameTheRarityAndTheFinish_andPagedByExtension() = runTest {
        stock()

        assertEquals(
            listOf("151"),
            api.listSets(1, 10, name = "eev").body()!!.items.map {
                it.setName
            }
        )
        assertEquals(
            listOf("Prismatic Evolutions"),
            api.listSets(1, 10, rarity = "rare").body()!!.items.map {
                it.setName
            }
        )
        assertEquals(
            listOf("151"),
            api.listSets(1, 10, finish = "holo").body()!!.items.map {
                it.setName
            }
        )
        val first = api.listSets(1, 2).body()!!
        val second = api.listSets(2, 2).body()!!
        assertEquals(listOf("151", "Prismatic Evolutions"), first.items.map { it.setName })
        assertEquals(listOf<String?>(null), second.items.map { it.setName })
        assertEquals(3, second.total)
        assertTrue(api.listSets(9, 2).body()!!.items.isEmpty())
        assertTrue(api.listSets(1, 10, name = "zzz").body()!!.items.isEmpty())
    }

    @Test
    fun theExtensionsOfTheSeed_matchWhatAshOwns() = runTest {
        val seeded = TestServer()
        seeded.signIn()
        val seededApi = MockInventoryApi(seeded.json, seeded.server, latencyMillis = 0)

        val sets = seededApi.listSets(1, 10).body()!!.items

        assertEquals(
            listOf("151", "Prismatic Evolutions", "Scarlet & Violet"),
            sets.map {
                it.setName
            }
        )
    }

    @Test
    fun theItems_ofTheExtensionScreen_areThoseOfTheExtension_orThePersonalOnes() = runTest {
        stock()

        val ofSet = api.listItems(1, 50, setId = "sv3pt5", sort = "set").body()!!.items
        val personal = api.listItems(1, 50, setId = "personal").body()!!.items

        assertEquals(
            listOf("Eevee", "Eevee", "Vaporeon", "Charizard ex"),
            ofSet.map {
                it.card.name
            }
        )
        assertEquals(listOf("Pikachu des Alpes"), personal.map { it.card.name })
    }

    @Test
    fun theQuantityAscSort_putsTheFewestCopiesFirst() = runTest {
        stock()

        assertEquals(
            listOf(
                "Charizard ex/holo",
                "Pikachu des Alpes/normal",
                "Vaporeon/normal",
                "Leafeon/normal",
                "Eevee/normal",
                "Eevee/holo"
            ),
            names("quantity_asc")
        )
    }
}
