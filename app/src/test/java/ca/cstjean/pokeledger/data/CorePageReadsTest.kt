package ca.cstjean.pokeledger.data

import ca.cstjean.pokeledger.data.common.readCorePagesConcurrent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CorePageReadsTest {
    @Test
    fun completePagesAreOrdered_withAtMostFourConcurrentReads() = runTest {
        var active = 0
        var maximum = 0
        val result = readCorePagesConcurrent({ true }, { it }) { page ->
            active++
            maximum = maxOf(active, maximum)
            delay(100)
            active--
            listOf(page) to 9
        }
        assertEquals((1..9).toList(), result)
        assertEquals(4, maximum)
        assertEquals(300L, testScheduler.currentTime)
    }

    @Test
    fun aChangedTotalNeverBecomesAPartialSuccess() = runTest {
        val failure = runCatching {
            readCorePagesConcurrent({ true }, { it }) { page ->
                listOf(page) to if (page == 1) 3 else 4
            }
        }.exceptionOrNull()
        assertTrue(failure is SerializationException)
    }

    @Test
    fun aSessionChangeStopsTheProjection() = runTest {
        var current = true
        val failure = runCatching {
            readCorePagesConcurrent({ current }, { it }) { page ->
                current = false
                listOf(page) to 1
            }
        }.exceptionOrNull()
        assertTrue(failure is CancellationException)
    }

    @Test
    fun aRepeatedItemWithAnUnchangedTotalIsRejected() = runTest {
        val failure = runCatching {
            readCorePagesConcurrent({ true }, { it }) { listOf(1) to 2 }
        }.exceptionOrNull()
        assertTrue(failure is SerializationException)
    }
}
