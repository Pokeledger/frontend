package ca.cstjean.pokeledger.data.history

import ca.cstjean.pokeledger.data.common.mock.InMemoryMockStorage
import ca.cstjean.pokeledger.data.common.mock.MockIdentity
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.history.mock.MockHistoryApi
import ca.cstjean.pokeledger.data.history.mock.MockHistoryScenarios
import ca.cstjean.pokeledger.data.history.remote.HistoryEventDto
import ca.cstjean.pokeledger.data.history.remote.ImportSummaryDto
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.ChangeFinishRequestDto
import ca.cstjean.pokeledger.domain.history.HistoryType
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The simulated history answers like docs/api/history.md, and the simulated inventory writes it. */
class MockHistoryApiTest {
    private val test = TestServer()
    private val history = MockHistoryApi(test.json, test.server, latencyMillis = 0)
    private val inventory = MockInventoryApi(test.json, test.server, latencyMillis = 0)

    private suspend fun all(limit: Int? = null): List<HistoryEventDto> {
        val events = mutableListOf<HistoryEventDto>()
        var cursor: String? = null
        do {
            val page = history.events(cursor, limit).body()!!
            events += page.items
            cursor = page.nextCursor
        } while (cursor != null)
        return events
    }

    private suspend fun everything() = history.events(null, 50, null, null).body()!!.items

    private suspend fun newestFirst() = history.events(null, null).body()!!.items

    @Test
    fun aRealAccountWithoutEvents_getsAnHonestEmptyHistory() = runTest {
        val storage = InMemoryMockStorage()
        val server = MockServer(
            test.json,
            storage,
            { MockIdentity.Remote("real", "session") }
        )
        val api = MockHistoryApi(test.json, server)

        // No example is shown; the history fills with the real changes of the account.
        val first = api.events(null, 20, null, null).body()!!
        assertTrue(first.items.isEmpty())
        assertNull(first.nextCursor)
        server.asUser(persist = false) {
            assertTrue(it.history.isEmpty())
            assertTrue(it.possessions.isEmpty())
            assertTrue(it.goals.isEmpty())
        }
    }

    @Test
    fun aType_keepsOnlyItsEvents_inTheSameOrder() = runTest {
        test.signIn()
        val everything = everything()

        HistoryType.entries.forEach { type ->
            val shown = history.events(null, 50, type.apiValue, null).body()!!.items

            assertEquals(
                type.apiValue,
                everything.filter { it.type == type.apiValue }.map { it.id },
                shown.map { it.id }
            )
        }
        assertTrue(history.events(null, 50, "acquisition", null).body()!!.items.isNotEmpty())
        assertEquals(1, history.events(null, 50, "import", null).body()!!.items.size)
    }

    @Test
    fun oldestFirst_reversesTheOrder_andPagesWithoutRepeatingOrSkipping() = runTest {
        test.signIn()
        val expected = everything().map { it.id }.reversed()

        listOf(1, 4, 7, 50).forEach { size ->
            val ids = mutableListOf<Int>()
            var cursor: String? = null
            do {
                val page = history.events(cursor, size, null, "asc").body()!!
                ids += page.items.map { it.id }
                cursor = page.nextCursor
            } while (cursor != null)

            assertEquals("limit $size", expected, ids)
        }
    }

    @Test
    fun aTypeAndAnOrder_workTogether_acrossPages() = runTest {
        test.signIn()
        val expected = everything().filter { it.type == "acquisition" }.map { it.id }.reversed()
        assertTrue(expected.size > 3)

        val ids = mutableListOf<Int>()
        var cursor: String? = null
        do {
            val page = history.events(cursor, 3, "acquisition", "asc").body()!!
            ids += page.items.map { it.id }
            cursor = page.nextCursor
        } while (cursor != null)

        assertEquals(expected, ids)
    }

    @Test
    fun anUnknownTypeOrOrder_isRefused_with400() = runTest {
        test.signIn()

        assertEquals(400, history.events(null, null, "restore", null).code())
        assertEquals(400, history.events(null, null, null, "sideways").code())
    }

    @Test
    fun withoutSession_itAnswers401() = runTest {
        test.token = null

        assertEquals(401, history.events(null, null).code())
    }

    @Test
    fun anAccountWithoutEvents_getsAnEmptyPage_notAnError() = runTest {
        test.signIn(MockSeed.ADMIN_ID)

        val response = history.events(null, null)

        assertEquals(200, response.code())
        assertTrue(response.body()!!.items.isEmpty())
        assertNull(response.body()!!.nextCursor)
    }

    @Test
    fun theDemoHistory_isOneImportLine_andMovements_newestFirst() = runTest {
        test.signIn()

        val events = all()

        // 200 cards were imported in one batch: one single line, never one per card (RM-HIS-02).
        assertEquals(1, events.count { it.type == "import" })
        val import = events.single { it.type == "import" }
        assertEquals(ImportSummaryDto(214, 160, 40, 3), import.summary)
        assertNull(import.card)
        assertEquals(26, events.size)
        // The import is the oldest: the list ends with it.
        assertEquals(import.id, events.last().id)
        val moments = events.map { Instant.parse(it.occurredAt) }
        assertEquals(moments.sortedDescending(), moments)
    }

    @Test
    fun everyMovement_hasItsDate_type_card_finishAndVariation() = runTest {
        test.signIn()

        val movements = all().filter { it.type != "import" }

        assertTrue(movements.isNotEmpty())
        movements.forEach {
            assertTrue(it.type in setOf("acquisition", "removal", "correction"))
            assertNotNull(it.card)
            assertNotNull(it.finish)
            assertNotNull(it.quantityDelta)
            Instant.parse(it.occurredAt)
        }
    }

    @Test
    fun successivePages_neverRepeatAnEvent_andCoverTheWholeHistory() = runTest {
        test.signIn()
        val expected = all(limit = 50).map { it.id }

        for (size in listOf(1, 2, 3, 7, 10, 25)) {
            val ids = all(limit = size).map { it.id }

            assertEquals("limit $size", ids.distinct(), ids)
            assertEquals("limit $size", expected, ids)
        }
    }

    @Test
    fun theLastPage_hasNoCursor_evenWhenItIsFull() = runTest {
        test.signIn()

        val full = history.events(null, 50).body()!!
        val exact = history.events(null, 26).body()!!

        assertNull(full.nextCursor)
        assertNull(exact.nextCursor)
        assertNotNull(history.events(null, 25).body()!!.nextCursor)
    }

    @Test
    fun twoEventsOfTheSameInstant_haveAFixedOrder_byDescendingId() = runTest {
        test.signIn()

        val ids = all().map { it.id }
        val tied = all().filter { event ->
            all().count { it.occurredAt == event.occurredAt } > 1
        }

        assertEquals(2, tied.size)
        assertTrue(tied[0].id > tied[1].id)
        assertEquals(ids, all().map { it.id })
        assertEquals(ids, all(limit = 3).map { it.id })
    }

    @Test
    fun anEventArrivingBetweenTwoPages_doesNotRepeatAnyLineOfTheNextPage() = runTest {
        test.signIn()
        val first = history.events(null, 5).body()!!

        // A new addition lands at the top while the user is still reading.
        inventory.addItem(AddItemRequestDto("sv3pt5-134", "normal", 1))
        val second = history.events(first.nextCursor, 5).body()!!

        val shown = first.items.map { it.id }.toSet()
        assertTrue(second.items.none { it.id in shown })
        assertEquals(5, second.items.size)
        // And the next read from the top shows the new event first.
        assertEquals("acquisition", newestFirst().first().type)
        assertEquals(27, all().size)
    }

    @Test
    fun anUnreadableCursor_answers400() = runTest {
        test.signIn()

        val response = history.events("not-a-cursor", null)

        assertEquals(400, response.code())
        assertTrue(response.errorBody()!!.string().contains("INVALID_CURSOR"))
    }

    @Test
    fun aLimitOutside1To50_isRefused_neverAdjusted() = runTest {
        test.signIn()

        // An invalid value answers 400 INVALID_QUERY.
        assertEquals(400, history.events(null, 0).code())
        assertEquals(400, history.events(null, -4).code())
        assertEquals(400, history.events(null, 51).code())
        assertEquals(20, history.events(null, null).body()!!.items.size)
        assertEquals(26, history.events(null, 50).body()!!.items.size)
    }

    @Test
    fun anAcquisition_isOneEventWithThePositiveVariation() = runTest {
        test.signIn(MockSeed.ADMIN_ID)

        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 2))
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 3))

        val events = newestFirst()
        assertEquals(2, events.size)
        assertEquals(listOf(3, 2), events.map { it.quantityDelta })
        assertTrue(events.all { it.type == "acquisition" && it.finish == "holo" })
        assertEquals("Eevee", events.first().card!!.name)
    }

    @Test
    fun eachAcquisition_keepsItsOwnScanMarker_likeCore() = runTest {
        test.signIn(MockSeed.ADMIN_ID)

        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 1, scanned = true))
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 2))

        // Newest first: the manual addition, then the scanned one.
        assertEquals(listOf(false, true), newestFirst().map { it.scanned })
    }

    @Test
    fun aRefusedOperation_writesNoEvent() = runTest {
        test.signIn(MockSeed.ADMIN_ID)

        assertEquals(400, inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 0)).code())
        assertEquals(400, inventory.addItem(AddItemRequestDto("sv3pt5-133", "gold", 1)).code())
        assertEquals(404, inventory.addItem(AddItemRequestDto("unknown-card", "normal", 1)).code())
        assertEquals(404, inventory.removeItem("missing").code())
        assertEquals(404, inventory.changeFinish("missing", ChangeFinishRequestDto("holo")).code())

        assertTrue(newestFirst().isEmpty())
    }

    @Test
    fun aQuantityCorrection_isSigned_andAnUnchangedQuantityIsNoEvent() = runTest {
        test.signIn(MockSeed.ADMIN_ID)
        val id = inventory.addItem(AddItemRequestDto("sv3pt5-133", "normal", 4)).body()!!.id

        inventory.changeFinish(id, ChangeFinishRequestDto("normal", quantity = 1))
        inventory.changeFinish(id, ChangeFinishRequestDto("normal", quantity = 1))
        inventory.changeFinish(id, ChangeFinishRequestDto("normal", quantity = 6))

        val corrections = newestFirst().filter { it.type == "correction" }
        assertEquals(listOf(5, -3), corrections.map { it.quantityDelta })
        assertTrue(corrections.all { it.previousFinish == null && it.finish == "normal" })
    }

    @Test
    fun aFinishChange_isOneCorrection_withTheFinishLeft() = runTest {
        test.signIn(MockSeed.ADMIN_ID)
        val id = inventory.addItem(AddItemRequestDto("sv3pt5-133", "normal", 2)).body()!!.id

        inventory.changeFinish(id, ChangeFinishRequestDto("holo"))

        val correction = newestFirst().first()
        assertEquals("correction", correction.type)
        assertEquals("holo", correction.finish)
        assertEquals("normal", correction.previousFinish)
        assertEquals(2, correction.quantityDelta)
        assertEquals(2, newestFirst().size)
    }

    @Test
    fun aFinishChangeWithANewQuantity_addsTheDifference_soTheStockCanBeRebuilt() = runTest {
        test.signIn(MockSeed.ADMIN_ID)
        val id = inventory.addItem(AddItemRequestDto("sv3pt5-133", "normal", 2)).body()!!.id

        inventory.changeFinish(id, ChangeFinishRequestDto("holo", quantity = 5))

        val corrections = newestFirst().filter { it.type == "correction" }
        assertEquals(listOf(3, 2), corrections.map { it.quantityDelta })
        assertEquals(listOf("holo", "holo"), corrections.map { it.finish })
        assertEquals(listOf(null, "normal"), corrections.map { it.previousFinish })
    }

    @Test
    fun aFinishMergedIntoAnExistingPossession_isRecordedToo() = runTest {
        test.signIn(MockSeed.ADMIN_ID)
        val normal = inventory.addItem(AddItemRequestDto("sv3pt5-133", "normal", 1)).body()!!.id
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 1))

        assertEquals(200, inventory.changeFinish(normal, ChangeFinishRequestDto("holo")).code())

        val last = newestFirst().first()
        assertEquals("correction", last.type)
        assertEquals("holo", last.finish)
        assertEquals("normal", last.previousFinish)
    }

    @Test
    fun aRemoval_isOneEventWithTheNegativeQuantity() = runTest {
        test.signIn(MockSeed.ADMIN_ID)
        val id = inventory.addItem(AddItemRequestDto("sv3pt5-25", "reverse", 3)).body()!!.id

        assertEquals(200, inventory.removeItem(id).code())

        val removal = newestFirst().first()
        assertEquals("removal", removal.type)
        assertEquals(-3, removal.quantityDelta)
        assertEquals("reverse", removal.finish)
        assertEquals("Pikachu", removal.card!!.name)
    }

    @Test
    fun theHistory_belongsToTheAccount() = runTest {
        test.signIn(MockSeed.ADMIN_ID)
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 1))
        assertEquals(1, newestFirst().size)

        test.signIn(MockSeed.ASH_ID)

        assertEquals(20, history.events(null, null).body()!!.items.size)
        assertFalse(all().any { it.id > 26 })
    }

    @Test
    fun theHistoryAccounts_failLikeTheirScenario() = runTest {
        test.signIn(MockHistoryScenarios.OFFLINE_ID)
        try {
            history.events(null, null)
            fail("Expected a network failure")
        } catch (_: IOException) {
            // Simulated network failure.
        }

        test.signIn(MockHistoryScenarios.SERVER_ERROR_ID)
        assertEquals(500, history.events(null, null).code())

        test.signIn(MockHistoryScenarios.TOO_MANY_REQUESTS_ID)
        assertEquals(429, history.events(null, null).code())
    }

    @Test
    fun theDefaultLatencyConstructor_exists() {
        MockHistoryApi(test.json, test.server)
    }
}
