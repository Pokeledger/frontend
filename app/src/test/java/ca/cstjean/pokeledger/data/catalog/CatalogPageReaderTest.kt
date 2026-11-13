package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogPageDto
import ca.cstjean.pokeledger.data.catalog.remote.readCatalogPages
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogPageReaderTest {
    private fun page(number: Int, total: Int = 18) = CatalogPageDto(
        (0..1).map { CatalogCardDto("${number * 2 + it}", "Card") },
        number,
        2,
        total
    )

    @Test
    fun fourReadsRunTogether_andReturnEveryCardInPageOrder() = runTest {
        var active = 0
        var maximum = 0
        val cards = readCatalogPages({ true }) { next ->
            active++
            maximum = maxOf(maximum, active)
            try {
                delay(100)
                page(next)
            } finally {
                active--
            }
        }
        assertEquals(4, maximum)
        assertEquals(300L, currentTime)
        assertEquals((2..19).map { it.toString() }, cards.map { it.id })
        assertEquals(0, active)
    }

    @Test
    fun aFailedPageCancelsItsSiblings_andNeverReturnsAPartialCatalog() = runTest {
        var active = 0
        try {
            readCatalogPages({ true }) { next ->
                active++
                try {
                    if (next == 3) throw IOException("Lost page")
                    delay(100)
                    page(next)
                } finally {
                    active--
                }
            }
            fail("Expected the read failure")
        } catch (_: IOException) {
            assertEquals(0, active)
        }
    }

    @Test
    fun aSessionChangeCancelsTheWholeRead() = runTest {
        var current = true
        try {
            readCatalogPages({ current }) { next ->
                if (next == 2) current = false
                page(next)
            }
            fail("Expected session cancellation")
        } catch (_: CancellationException) {
            assertTrue(!current)
        }
    }

    @Test
    fun aChangedTotalOrMissingOrDuplicateCardsAreRejected() = runTest {
        for (bad in listOf("total", "empty", "duplicate")) {
            try {
                readCatalogPages({ true }) { next ->
                    when {
                        next == 3 && bad == "total" -> page(next, 20)
                        next == 3 && bad == "empty" -> page(next).copy(items = emptyList())
                        next == 3 && bad == "duplicate" -> page(2).copy(page = next)
                        else -> page(next)
                    }
                }
                fail("Expected incomplete read: $bad")
            } catch (_: SerializationException) {
                // No partial projection is returned, whichever page failed.
            }
        }
    }
}
