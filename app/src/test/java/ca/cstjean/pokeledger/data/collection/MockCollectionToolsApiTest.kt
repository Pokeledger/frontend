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
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The simulated import and statistics routes through the real repository (docs/api/collection-tools-contract.md). */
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

    // Core refuses a line whose field count differs from the header: the short test lines are padded.
    private fun csv(vararg lines: String): ByteArray {
        val width = HEADER.count { it == ',' }
        return (
            listOf(HEADER) +
                lines.map { it + ",".repeat((width - it.count { c -> c == ',' }).coerceAtLeast(0)) }
            )
            .joinToString("\r\n").toByteArray()
    }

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
            { throw IOException("lost") }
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
            "sv3pt5-133,holo,3,151,133,Eevee,,en,Pokemon",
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
        assertEquals("FINISH_UNAVAILABLE", preview.rows[4].reasonCode)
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

    private suspend fun previewOf(text: String) =
        repository.preview("import.csv", text.toByteArray())

    @Test
    fun aCollectHoloStyleFile_isMatchedBySetNumberAndName_withItsAliases() = runTest {
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 1))
        val result = previewOf(
            "product_name,collector_number,set_name,product_kind,language,quantity,condition," +
                "printing_variance," +
                "purchase_price\r\n" +
                "eevee,133,151,card,en,2,Near Mint,holofoil,1.50\r\n" +
                "Eevee,133,151,card,en,1,,reverseHolofoil,\r\n" +
                "Eevee,134,151,card,en,1,,holofoil,\r\n"
        ) as ImportPreviewResult.Success

        val rows = result.preview.rows
        assertEquals(
            listOf(ImportRowStatus.RECOGNIZED, ImportRowStatus.RECOGNIZED),
            rows.take(2).map {
                it.status
            }
        )
        assertEquals(Finish.HOLO, rows[0].finish)
        assertEquals(1, rows[0].existingQuantity)
        assertEquals(3, rows[0].resultingQuantity)
        assertEquals(Finish.REVERSE, rows[1].finish)
        // Eevee 134 does not exist: the name and the number must both point to the same card.
        assertEquals("CARD_NOT_FOUND", rows[2].reasonCode)
        assertEquals(3L, result.preview.summary.copiesToAdd)
    }

    @Test
    fun theOfficialCollectHoloSample_neverInventsACardOrAFinish() = runTest {
        val file = checkNotNull(
            javaClass.getResource("/import/collectholo-portfolio.csv")
        ).readBytes()
        val rows = (
            (
                repository.preview(
                    "portfolio.csv",
                    file
                )
                ) as ImportPreviewResult.Success
            ).preview.rows

        assertEquals(15, rows.size)
        // Nothing of this sample is in the simulated catalog, and nothing is represented by something else.
        assertTrue(rows.none { it.status == ImportRowStatus.RECOGNIZED })
        assertEquals("CARD_NOT_FOUND", rows[0].reasonCode)
        // Graded (PSA 10), other languages (ja, de, it).
        listOf(1, 2, 3, 4, 5).forEach {
            assertEquals("UNSUPPORTED_CARD_REPRESENTATION", rows[it].reasonCode)
        }
        // « Alt Art » is not a finish of PokeLedger; a sealed product has no collector number.
        assertEquals("INVALID_FINISH", rows[10].reasonCode)
        assertEquals("MISSING_CARD_IDENTITY", rows[11].reasonCode)
        assertEquals(
            0L,
            (
                repository.preview(
                    "p.csv",
                    file
                ) as ImportPreviewResult.Success
                ).preview.summary.copiesToAdd
        )
    }

    @Test
    fun anExternalVariantOrAnotherLanguage_isReportedNotSubstituted() = runTest {
        val rows = preview(
            "sv3pt5-133,holo,1,151,133,Eevee,Holofoil,en,Pokemon",
            "sv3pt5-133,normal,1,151,133,Eevee,,fr,Pokemon",
            "sv3pt5-133,normal,1,151,133,Eevee,,en,Lorcana",
            "sv3pt5-133,normal,1,151,133,Eevee,,en,Pokemon"
        ).rows

        assertEquals(
            listOf(
                "UNSUPPORTED_CARD_REPRESENTATION",
                "UNSUPPORTED_CARD_REPRESENTATION",
                "UNSUPPORTED_CARD_REPRESENTATION",
                null
            ),
            rows.map { it.reasonCode }
        )
        assertEquals(ImportRowStatus.RECOGNIZED, rows[3].status)
    }

    @Test
    fun aLineThatDoesNotMatchTheHeader_orHasNoIdentity_isRefusedWithItsReason() = runTest {
        val file = "pokeledger_card_id,finish,quantity,set_name,number,name\r\n" +
            "sv3pt5-133,normal,1\r\n" +
            ",normal,1,151,,Eevee\r\n"
        val rows = (previewOf(file) as ImportPreviewResult.Success).preview.rows
        assertEquals(
            listOf("INVALID_COLUMN_COUNT", "MISSING_CARD_IDENTITY"),
            rows.map {
                it.reasonCode
            }
        )
        assertEquals(
            ImportPreviewResult.Invalid,
            previewOf("finish,quantity\r\nnormal,1\r\n")
        )
        assertEquals(
            ImportPreviewResult.Invalid,
            previewOf("name,name,finish,quantity,set_name,number\r\n")
        )
    }

    private companion object {
        const val HEADER =
            "pokeledger_card_id,finish,quantity,set_name,number,name,variant,language,game"
    }
}
