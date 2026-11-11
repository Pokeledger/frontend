package ca.cstjean.pokeledger.data.inventory

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.StoredPossession
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.mock.inventoryCsv
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.LocalCardRequestDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryExportTest {
    private val test = TestServer(TestServer::emptySeed)
    private val api = MockInventoryApi(test.json, test.server, latencyMillis = 0)

    @Test
    fun downloadPreservesQuantitiesAndFinishesAndIsPrivate() = runTest {
        assertEquals(401, api.exportInventory().code())
        test.signIn()
        api.addItem(AddItemRequestDto("sv3pt5-133", "normal", 2))
        api.addItem(AddItemRequestDto("sv3pt5-133", "reverse", 4))
        api.addItem(AddItemRequestDto("sv3pt5-151", "holo", 1))

        val response = api.exportInventory()
        assertEquals(200, response.code())
        assertEquals(
            "attachment; filename=pokeledger-inventory.csv",
            response.headers()["Content-Disposition"]
        )
        val body = requireNotNull(response.body())
        assertEquals("text/csv; charset=utf-8", body.contentType().toString())
        assertEquals(fixture("example.csv"), body.use { it.string() })

        test.signIn(MockSeed.ADMIN_ID)
        assertEquals(fixture("empty.csv"), api.exportInventory().body()?.use { it.string() })
    }

    @Test
    fun customCardKeepsItsIdentityWithoutAnInventedExternalMatch() = runTest {
        test.signIn()
        val name = "Custom card"
        val local = api.createLocalCard(
            LocalCardRequestDto(
                name = name,
                supertype = "Pokémon",
                verificationId = MockCatalogData.verificationIdFor(name)
            )
        )
        val cardId = requireNotNull(local.body()).id
        assertTrue(api.addItem(AddItemRequestDto(cardId, "holo", 150)).isSuccessful)
        assertEquals(
            fixture("empty.csv") + "$cardId,holo,150,,,,,,\r\n",
            api.exportInventory().body()?.use { it.string() }
        )
    }

    @Test
    fun csvEscapesCatalogNames() {
        val card = requireNotNull(MockCatalogData.find("sv3pt5-133"))
            .copy(name = "Pokémon, \"test\"")
        val csv = inventoryCsv(listOf(StoredPossession("owned", card.id, "normal", 3))) { card }

        val row = "sv3pt5-133,normal,3,151,133,\"Pokémon, \"\"test\"\"\",,en,Pokemon\r\n"
        assertEquals(fixture("empty.csv") + row, csv)
    }

    private fun fixture(name: String) =
        checkNotNull(javaClass.getResource("/inventory/$name")).readText()
}
