package ca.cstjean.pokeledger.ui.valuation

import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.valuation.CollectionValuation
import ca.cstjean.pokeledger.domain.valuation.ValuationRepository
import ca.cstjean.pokeledger.domain.valuation.ValuationResult
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ValuationViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val snapshot = CollectionValuation("CAD", Instant.EPOCH, null, emptyList())

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadsRefreshesKeepsTheLastDatedSnapshotOnFailure_andRecovers() = runTest(dispatcher) {
        var calls = 0
        var gate = CompletableDeferred<ValuationResult>()
        val model = ValuationViewModel(object : ValuationRepository {
            override suspend fun estimate(): ValuationResult {
                calls++
                return gate.await()
            }
        })
        assertTrue(model.state.value.isLoading)
        model.refresh()
        model.refresh()
        advanceUntilIdle()
        assertEquals(1, calls)
        gate.complete(ValuationResult.Success(snapshot))
        advanceUntilIdle()
        assertFalse(model.state.value.isLoading)
        assertEquals(snapshot, model.state.value.valuation)

        gate = CompletableDeferred()
        model.refresh()
        assertTrue(model.state.value.isRefreshing)
        assertEquals(snapshot, model.state.value.valuation)
        advanceUntilIdle()
        gate.complete(ValuationResult.Failed(RequestFailure.NETWORK))
        advanceUntilIdle()
        assertEquals(snapshot, model.state.value.valuation)
        assertEquals(RequestFailure.NETWORK, model.state.value.failure)
        assertFalse(model.state.value.isRefreshing)

        val updated = snapshot.copy(estimatedAt = Instant.EPOCH.plusSeconds(60))
        gate = CompletableDeferred(ValuationResult.Success(updated))
        model.refresh()
        advanceUntilIdle()
        assertNull(model.state.value.failure)
        assertEquals(updated, model.state.value.valuation)
    }

    @Test
    fun firstRequestFailure_isNotAnEmptySuccess_andANewSessionStartsClean() = runTest(dispatcher) {
        val repository = object : ValuationRepository {
            override suspend fun estimate() = ValuationResult.Failed(RequestFailure.SERVER)
        }
        val model = ValuationViewModel(repository)
        model.refresh()
        advanceUntilIdle()
        assertNull(model.state.value.valuation)
        assertFalse(model.state.value.isLoading)
        assertEquals(RequestFailure.SERVER, model.state.value.failure)
        assertEquals(ValuationUiState(), ValuationViewModel(repository).state.value)
    }
}
