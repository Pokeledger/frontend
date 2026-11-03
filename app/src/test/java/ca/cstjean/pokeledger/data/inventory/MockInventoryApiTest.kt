package ca.cstjean.pokeledger.data.inventory

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.ChangeFinishRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.LocalCardRequestDto
import ca.cstjean.pokeledger.di.NetworkModule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Requests a well-behaved app never sends: the simulated server still refuses them. */
class MockInventoryApiTest {
    private val json = NetworkModule.json()
    private val api = MockInventoryApi(json, latencyMillis = 0)

    @Test
    fun theDefaultLatencyConstructors_exist() {
        MockInventoryApi(json)
        MockCatalogApi(json)
    }

    @Test
    fun anUnknownFinish_isRefusedOnAddAndOnChange() = runTest {
        assertEquals(400, api.addItem(AddItemRequestDto("mock-card-eevee", "promo", 1)).code())
        val added = api.addItem(AddItemRequestDto("mock-card-eevee", "normal", 1)).body()!!

        assertEquals(400, api.changeFinish(added.id, ChangeFinishRequestDto("promo")).code())
    }

    @Test
    fun aPersonalCardWithABadNameOrCategory_isRefused() = runTest {
        fun request(name: String, category: String = "pokemon") = LocalCardRequestDto(
            name = name,
            category = category,
            verificationId = MockCatalogData.verificationIdFor(name)
        )

        assertEquals(400, api.createLocalCard(request("a".repeat(101))).code())
        assertEquals(400, api.createLocalCard(request("X", category = "item")).code())
    }

    @Test
    fun aPersonalCardWithTooLongOptionalFields_isRefused() = runTest {
        fun request(number: String? = null, rarity: String? = null) = LocalCardRequestDto(
            name = "X",
            collectorNumber = number,
            category = "pokemon",
            rarity = rarity,
            verificationId = MockCatalogData.verificationIdFor("X")
        )

        assertEquals(400, api.createLocalCard(request(number = "1".repeat(21))).code())
        assertEquals(400, api.createLocalCard(request(rarity = "r".repeat(51))).code())
        assertEquals(201, api.createLocalCard(request("1".repeat(20), "r".repeat(50))).code())
    }

    @Test
    fun aPersonalCard_keepsItsOptionalFieldsOrDropsBlankOnes() = runTest {
        val full = api.createLocalCard(
            LocalCardRequestDto(
                name = "X",
                collectorNumber = " 1/2 ",
                category = "energy",
                rarity = " Rare ",
                verificationId = MockCatalogData.verificationIdFor("X")
            )
        ).body()!!
        val blank = api.createLocalCard(
            LocalCardRequestDto(
                name = "Y",
                collectorNumber = " ",
                category = "energy",
                rarity = "",
                verificationId = MockCatalogData.verificationIdFor("Y")
            )
        ).body()!!

        assertEquals("1/2", full.collectorNumber)
        assertEquals("Rare", full.rarity)
        assertNull(blank.collectorNumber)
        assertNull(blank.rarity)
    }

    @Test
    fun changingAFinish_doesNotMergeWithAnotherCard() = runTest {
        val eevee = api.addItem(AddItemRequestDto("mock-card-eevee", "holo", 1)).body()!!
        api.addItem(AddItemRequestDto("mock-card-vaporeon", "reverse", 4))

        val moved = api.changeFinish(eevee.id, ChangeFinishRequestDto("reverse")).body()!!

        assertEquals(eevee.id, moved.id)
        assertEquals(1, moved.quantity)
        assertEquals(2, api.listItems(1, 10).body()!!.total)
    }
}
