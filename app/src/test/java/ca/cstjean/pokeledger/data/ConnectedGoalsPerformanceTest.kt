package ca.cstjean.pokeledger.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1LocalRoutes
import ca.cstjean.pokeledger.data.common.mock.MockIdentity
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockState
import ca.cstjean.pokeledger.data.common.mock.MockStorage
import ca.cstjean.pokeledger.data.common.mock.MockUserData
import ca.cstjean.pokeledger.data.common.mock.StoredGoal
import ca.cstjean.pokeledger.data.common.mock.StoredPossession
import ca.cstjean.pokeledger.data.goals.mock.ConnectedMockGoalsApi
import ca.cstjean.pokeledger.data.goals.mock.MockGoalsApi
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.CoreV1InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.create

@RunWith(AndroidJUnit4::class)
class ConnectedGoalsPerformanceTest {
    private class Storage(var text: String? = null) : MockStorage {
        var writes = 0
        override fun read() = text
        override fun write(text: String) {
            writes++
            this.text = text
        }
    }
    private val http = CoreHttpTestSupport()
    private val storage = Storage()
    private var identity: MockIdentity? = MockIdentity.Remote("a", "session-a")
    private val server = MockServer(http.json, storage, { identity }, { MockState() })
    private val changes = InventoryChanges()
    private val retrofit get() = http.retrofit().newBuilder().client(
        OkHttpClient.Builder().callTimeout(2, TimeUnit.SECONDS).build()
    ).build()
    private val catalog by lazy {
        CoreV1CatalogApi(
            retrofit.create<CatalogApi>(),
            MockCatalogApi(http.json, 0),
            retrofit.create<CoreV1LocalRoutes>(),
            server
        )
    }
    private val remote by lazy { retrofit.create<InventoryApi>() }
    private val inventory by lazy { CoreV1InventoryApi(remote, remote, server, retrofit.create()) }
    private val goals by lazy {
        ConnectedMockGoalsApi(
            MockGoalsApi(http.json, server, 0),
            catalog,
            inventory,
            server,
            changes
        )
    }
    private fun stored(id: String) =
        StoredGoal(id, "Goal $id", "custom", null, listOf(TargetRequestDto("c1", 3, "high")))
    private fun page(quantity: Int) =
        """{"items":[{"id":"12","card":${CoreHttpTestSupport.CARD},""" +
            """"finish":"holo","quantity":$quantity,"duplicates":${quantity - 1}}],""" +
            """"page":1,"pageSize":100,"total":1}"""

    @Before fun start() = http.start()

    @After fun close() = http.close()

    @Test
    fun oneFreshInventoryReadServesTheListAndAllItsStrips_withoutDiskWrites() = runTest {
        server.asUser { data -> data.goals += listOf(stored("g1"), stored("g2"), stored("g3")) }
        val writes = storage.writes
        http.enqueue(200, page(2))
        assertEquals(3, goals.listGoals().body()!!.items.size)
        val details = listOf("g1", "g2", "g3").map { id ->
            async { goals.getPreparedGoal(id).body()!! }
        }.awaitAll()
        assertTrue(details.all { it.targets.single().owned == 2 })
        assertEquals(1, http.server.requestCount)
        assertEquals(writes, storage.writes)
        assertFalse(storage.text!!.contains("remoteCards"))

        http.enqueue(200, page(4))
        assertEquals(1, goals.listGoals().body()!!.items.first().progress!!.completed)
        assertEquals(2, http.server.requestCount)
        changes.changed()
        http.enqueue(200, page(1))
        assertEquals(1, goals.getPreparedGoal("g1").body()!!.targets.single().owned)
        assertEquals(3, http.server.requestCount)
        repeat(3) { assertEquals("/collection/items", http.server.takeRequest().url.encodedPath) }
    }

    @Test
    fun anEmptyListDoesNotDownloadCatalogOrInventory() = runTest {
        assertTrue(goals.listGoals().body()!!.items.isEmpty())
        assertTrue(goals.missingCards().body()!!.items.isEmpty())
        assertEquals(0, http.server.requestCount)
        assertEquals(0, storage.writes)
    }

    @Test
    fun aMissingTargetFetchesOnlyItsCard_andReusesMetadataAfterRefresh() = runTest {
        server.asUser { it.goals += stored("g1") }
        val empty = """{"items":[],"page":1,"pageSize":100,"total":0}"""
        http.enqueue(200, empty)
        http.enqueue(200, CoreHttpTestSupport.CARD)
        assertEquals(0, goals.listGoals().body()!!.items.single().progress!!.completed)
        assertEquals("/collection/items", http.server.takeRequest().url.encodedPath)
        assertEquals("/catalog/cards/c1", http.server.takeRequest().url.encodedPath)
        http.enqueue(200, empty)
        goals.listGoals()
        assertEquals("/collection/items", http.server.takeRequest().url.encodedPath)
        assertEquals(3, http.server.requestCount)
    }

    @Test
    fun aFailedRefreshCannotReuseAnOlderPreparedResult() = runTest {
        server.asUser { it.goals += stored("g1") }
        http.enqueue(200, page(2))
        goals.listGoals()
        http.enqueueError(503, "UNAVAILABLE")
        assertEquals(503, goals.getGoal("g1").code())
        http.enqueue(200, page(4))
        assertEquals(4, goals.getPreparedGoal("g1").body()!!.targets.single().owned)
        assertEquals(3, http.server.requestCount)
    }

    @Test
    fun preparedDataNeverCrossesAccounts() = runTest {
        server.asUser { it.goals += stored("g1") }
        http.enqueue(200, page(2))
        goals.listGoals()
        identity = MockIdentity.Remote("b", "session-b")
        http.enqueue(200, """{"items":[],"page":1,"pageSize":100,"total":0}""")
        assertEquals(404, goals.getPreparedGoal("g1").code())
        assertTrue(server.asUser(persist = false) { it.goals.isEmpty() } == true)
    }

    @Test
    fun oldCatalogProjectionsAreCompacted_withoutLosingGoalsOrPhotos() = runTest {
        val data = MockUserData(
            possessions = mutableListOf(StoredPossession("p1", "c1", "holo", 1, "saved.jpg", true)),
            goals = mutableListOf(stored("saved-goal"))
        )
        val state = MockState(users = mutableMapOf("remote:a" to data))
        val base = http.json.encodeToString(MockState.serializer(), state)
        val legacy = base.replace(
            "\"possessions\":",
            "\"remoteCards\":[${CoreHttpTestSupport.CARD}],\"remoteCatalog\":true,\"possessions\":"
        )
        val disk = Storage(legacy)
        repeat(2) {
            val restarted = MockServer(http.json, disk, { identity }, { MockState() })
            restarted.asUser(persist = false) { loaded ->
                assertEquals("saved-goal", loaded.goals.single().id)
                assertEquals("saved.jpg", loaded.possessions.single().photo)
                assertTrue(loaded.possessions.single().cover)
                assertTrue(loaded.remoteCards.isEmpty())
            }
        }
        assertFalse(disk.text!!.contains("remoteCards"))
        assertEquals(1, disk.writes)
    }
}
