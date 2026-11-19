package ca.cstjean.pokeledger.data.valuation

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.StoredPossession
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.PossessionPageDto
import ca.cstjean.pokeledger.data.valuation.mock.MockValuationApi
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.valuation.ValuationResult
import java.math.BigDecimal
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Response

@RunWith(AndroidJUnit4::class)
class MockValuationApiTest {
    private val test = TestServer()
    private val inventory = MockInventoryApi(test.json, test.server, 0)
    private var at = Instant.parse("2026-11-13T19:00:00Z")

    private fun api(scenario: String = "success", items: InventoryApi = inventory) =
        MockValuationApi(test.json, test.server, items, scenario) { at }

    @Test
    fun pricesFollowTheSignedInInventory_andRefreshReadsNewQuantitiesAndDate() = runTest {
        test.signIn()
        val before = api().estimate().body()!!.toDomain()
        assertTrue(before.items.isNotEmpty())
        assertTrue(before.unpricedCopies > 0)
        assertEquals("CAD", before.currency)
        inventory.addItem(AddItemRequestDto("sv3pt5-25", "normal", 2))
        at = at.plusSeconds(60)
        val after = api().estimate().body()!!.toDomain()
        assertEquals(before.total!!.add(BigDecimal("2.50")), after.total)
        assertEquals(at, after.estimatedAt)
        assertEquals(at, after.items.first { it.price != null }.price!!.referencedAt)
        test.signIn(MockSeed.ADMIN_ID)
        assertTrue(api().estimate().body()!!.items.isEmpty())
    }

    @Test
    fun allMissingAndSourceOutage_areNotAnEmptyCollectionOrZeroTotal() = runTest {
        test.signIn()
        listOf("unknown", "source-unavailable").forEach { scenario ->
            val result = api(scenario).estimate().body()!!.toDomain()
            assertTrue(result.items.isNotEmpty())
            assertNull(result.total)
            assertTrue(result.unpricedCopies > 0)
            assertEquals(scenario == "source-unavailable", result.sourceUnavailable)
        }
        val empty = api("empty").estimate().body()!!.toDomain()
        assertTrue(empty.items.isEmpty())
        assertNull(empty.total)
    }

    @Test
    fun simulatedFailuresUseTheSameRepository_andDoNotTouchTheInventory() = runTest {
        test.signIn()
        val before = inventory.listItems(1, 50).body()
        listOf(
            "offline" to RequestFailure.NETWORK,
            "servererror" to RequestFailure.SERVER,
            "refused" to RequestFailure.SERVER,
            "toomany" to RequestFailure.TOO_MANY_REQUESTS
        ).forEach { (scenario, failure) ->
            val repository = ValuationRepositoryImpl(api(scenario), ApiCaller(test.json))
            assertEquals(ValuationResult.Failed(failure), repository.estimate())
            assertEquals(before, inventory.listItems(1, 50).body())
        }
        test.token = null
        assertEquals(401, api().estimate().code())
    }

    @Test
    fun allPagesAreRead_andNothingIsPersistedByValuation() = runTest {
        test.signIn()
        test.server.asUser { data ->
            data.possessions.clear()
            repeat(121) {
                data.localCards += MockCatalogData.cards.first().copy(id = "c$it")
                data.possessions += StoredPossession("p$it", "c$it", "normal", 2)
            }
        }
        val before = test.storage.read()
        val result = api().estimate().body()!!
        assertEquals(121, result.items.size)
        assertEquals(BigDecimal("302.50"), result.total!!.toBigDecimal())
        assertEquals(before, test.storage.read())
        result.toDomain()
    }

    @Test
    fun aFailedLaterPageOrSessionChange_cannotBecomeAPartialTotal() = runTest {
        test.signIn()
        var calls = 0
        var changeSession = false
        val broken = object : InventoryApi by inventory {
            override suspend fun listItems(
                page: Int,
                pageSize: Int,
                name: String?,
                setId: String?,
                rarity: String?,
                finish: String?,
                cardId: String?,
                nationalPokedexNumber: Int?,
                quantity: Int?,
                minQuantity: Int?,
                sort: String?
            ): Response<PossessionPageDto> {
                calls++
                if (changeSession) {
                    val first = inventory.listItems(1, 50).body()!!
                    test.token = null
                    return Response.success(first)
                }
                return if (page > 1) {
                    Response.error(503, okhttp3.ResponseBody.EMPTY)
                } else {
                    Response.success(inventory.listItems(1, 50).body()!!.copy(total = 60))
                }
            }
        }
        assertEquals(503, api(items = broken).estimate().code())
        assertTrue(calls > 1)
        changeSession = true
        val failure = runCatching { api(items = broken).estimate() }.exceptionOrNull()
        assertTrue(failure is CancellationException)
    }
}
