package ca.cstjean.pokeledger.data.collection

import ca.cstjean.pokeledger.data.collection.mock.MockCollectionToolsApi
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.collection.ImportConfirmResult
import ca.cstjean.pokeledger.domain.collection.ImportLimits
import ca.cstjean.pokeledger.domain.collection.ImportPreview
import ca.cstjean.pokeledger.domain.collection.ImportPreviewResult
import ca.cstjean.pokeledger.domain.collection.ImportRowStatus
import ca.cstjean.pokeledger.domain.collection.ImportSummary
import ca.cstjean.pokeledger.domain.collection.StatisticsResult
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The simulated N2 routes through the real repository (docs/api/collection-tools-contract.md). */
class MockCollectionToolsApiTest {
    private val test = TestServer(TestServer::emptySeed)
    private var now = 1_000_000L
    private val inventory = MockInventoryApi(test.json, test.server, latencyMillis = 0)
    private val repository = CollectionToolsRepositoryImpl(
        MockCollectionToolsApi(test.json, test.server, 0, clock = { now }),
        ApiCaller(test.json),
        InventoryChanges()
    )

    @Before
    fun signIn() = runTest { test.signIn(MockSeed.ASH_ID) }

    private fun csv(vararg lines: String) =
        (listOf(HEADER) + lines).joinToString("\r\n").toByteArray()

    private suspend fun preview(vararg lines: String): ImportPreview =
        (repository.preview("import.csv", csv(*lines)) as ImportPreviewResult.Success).preview

    private suspend fun quantity(cardId: String, finish: String) =
        inventory.listItems(1, 50, cardId = cardId).body()!!.items.firstOrNull {
            it.finish == finish
        }?.quantity

    @Test
    fun aRealInventoryWriteThatStopsMidway_isReportedAsPartial() = runTest {
        val failures = listOf<suspend () -> Boolean>(
            { false },
            { throw java.io.IOException("lost") }
        )
        for (failure in failures) {
            val written = mutableListOf<String>()
            val api = MockCollectionToolsApi(test.json, test.server, 0, clock = { now })
                .withInventory({}) { cardId, _, _ ->
                    if (written.isEmpty()) {
                        written += cardId
                        true
                    } else {
                        failure()
                    }
                }
            val tools = CollectionToolsRepositoryImpl(api, ApiCaller(test.json), InventoryChanges())
            val preview = (
                tools.preview(
                    "import.csv",
                    csv("sv3pt5-133,holo,1", "sv3pt5-134,normal,2")
                ) as ImportPreviewResult.Success
                ).preview
            assertEquals(ImportConfirmResult.Partial, tools.confirm(preview))
            assertEquals(1, written.size)
        }
    }

    @Test
    fun repeatedRowsCannotOverflowStockAndTotalsUseLong() = runTest {
        val preview = preview(
            "sv3pt5-133,holo,${Int.MAX_VALUE}",
            "sv3pt5-133,holo,1",
            "sv3pt5-134,normal,${Int.MAX_VALUE}"
        )
        assertEquals(ImportRowStatus.INVALID, preview.rows[1].status)
        assertEquals(2L * Int.MAX_VALUE, preview.summary.copiesToAdd)
        val result = repository.confirm(preview) as ImportConfirmResult.Success
        assertEquals(2L * Int.MAX_VALUE, result.summary.copiesAdded)
        assertEquals(Int.MAX_VALUE, quantity("sv3pt5-133", "holo"))
    }

    @Test
    fun legacyCardsRemainReadableButCannotBeAddedOrImported() = runTest {
        val legacy = test.legacyCard("Ancienne carte")
        assertEquals(404, inventory.addItem(AddItemRequestDto(legacy.card.id, "normal", 1)).code())
        assertEquals(
            ImportRowStatus.UNRECOGNIZED,
            preview("${legacy.card.id},normal,1").rows.single().status
        )
        assertEquals(1, quantity(legacy.card.id, "normal"))
    }

    @Test
    fun thePreview_sortsTheLines_andWritesNothing() = runTest {
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 2))

        val preview = preview(
            "sv3pt5-133,holo,3,151,133,Eevee,Holofoil,en,Pokemon",
            "sv3pt5-133,holo,1,,,,,,",
            "unknown-1,normal,1,,,,,,",
            "sv3pt5-134,gold,1,,,,,,",
            "sv3pt5-151,normal,1,,,,,,",
            "sv3pt5-25,normal,0,,,,,,"
        )

        assertEquals(
            listOf(
                ImportRowStatus.RECOGNIZED,
                ImportRowStatus.RECOGNIZED,
                ImportRowStatus.UNRECOGNIZED,
                ImportRowStatus.INVALID,
                ImportRowStatus.INVALID,
                ImportRowStatus.INVALID
            ),
            preview.rows.map { it.status }
        )
        // Two lines of the same card and finish add up: 2 → 5 → 6.
        assertEquals(listOf(2, 5), preview.rows.take(2).map { it.existingQuantity })
        assertEquals(listOf(5, 6), preview.rows.take(2).map { it.resultingQuantity })
        assertEquals("FINISH_NOT_AVAILABLE", preview.rows[4].reasonCode)
        assertEquals(4L, preview.summary.copiesToAdd)
        assertEquals(2, quantity("sv3pt5-133", "holo"))
    }

    @Test
    fun confirming_addsCumulatively_once_withASingleHistoryEvent() = runTest {
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 2))
        val preview =
            preview("sv3pt5-133,holo,3,,,,,,", "sv3pt5-25,normal,2,,,,,,", "nope,normal,1,,,,,,")
        val events = test.server.asUser { it.history.size }!!

        val result = repository.confirm(preview)

        assertEquals(ImportConfirmResult.Success(ImportSummary(5, 1, 1, 1)), result)
        assertEquals(5, quantity("sv3pt5-133", "holo"))
        assertEquals(2, quantity("sv3pt5-25", "normal"))
        // Replayed (lost answer): the same result, nothing added twice.
        assertEquals(result, repository.confirm(preview))
        assertEquals(5, quantity("sv3pt5-133", "holo"))
        assertEquals(
            listOf("import"),
            test.server.asUser {
                it.history.drop(events).map { e -> e.type }
            }
        )
    }

    @Test
    fun aChangedInventory_orAnOldPreview_needsANewPreview() = runTest {
        val stale = preview("sv3pt5-133,holo,1,,,,,,")
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 1))
        assertEquals(ImportConfirmResult.Stale, repository.confirm(stale))

        val expired = preview("sv3pt5-133,holo,1,,,,,,")
        now += 31 * 60 * 1000
        assertEquals(ImportConfirmResult.Expired, repository.confirm(expired))
        assertEquals(1, quantity("sv3pt5-133", "holo"))
    }

    @Test
    fun aBadFile_isRefusedBeforeAnyPreview() = runTest {
        assertEquals(
            ImportPreviewResult.Invalid,
            repository.preview("x.csv", "name,qty\r\nEevee,1".toByteArray())
        )
        val tooMany = csv(*Array(ImportLimits.MAX_LINES + 1) { "sv3pt5-133,holo,1,,,,,," })
        assertEquals(ImportPreviewResult.TooLarge, repository.preview("x.csv", tooMany))
        assertEquals(
            ImportPreviewResult.TooLarge,
            repository.preview("x.csv", ByteArray(ImportLimits.MAX_BYTES + 1))
        )
    }

    @Test
    fun theStatistics_countTheWholeFilteredCollection() = runTest {
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 3))
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "normal", 1))
        inventory.addItem(AddItemRequestDto("sv3pt5-199", "holo", 1))

        val all = (repository.statistics(null, null, null) as StatisticsResult.Success).statistics
        assertEquals(5L, all.copies)
        assertEquals(2, all.distinctCards)
        assertEquals(3, all.references)
        assertEquals(2L, all.duplicates)
        val set151 = all.sets.single()
        assertEquals(1, set151.base.completed)
        assertEquals(1, set151.secret?.completed)
        assertTrue(set151.base.total > 1)

        val holo = (
            repository.statistics(
                null,
                null,
                Finish.HOLO
            ) as StatisticsResult.Success
            ).statistics
        assertEquals(4L, holo.copies)
        val none = (repository.statistics("sv1", null, null) as StatisticsResult.Success).statistics
        assertEquals(0L, none.copies)
        assertNull(none.sets.firstOrNull())
    }

    @Test
    fun overflowingImport_isRefusedWithoutChangingStock() = runTest {
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", Int.MAX_VALUE))
        val preview = preview("sv3pt5-133,holo,1,,,,,,")
        assertEquals(ImportRowStatus.INVALID, preview.rows.single().status)
        assertEquals(0L, preview.summary.copiesToAdd)
        repository.confirm(preview)
        assertEquals(Int.MAX_VALUE, quantity("sv3pt5-133", "holo"))
    }

    private companion object {
        const val HEADER =
            "pokeledger_card_id,finish,quantity,set_name,number,name,variant,language,game"
    }
}
