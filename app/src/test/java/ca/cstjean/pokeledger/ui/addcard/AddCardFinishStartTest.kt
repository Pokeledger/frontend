package ca.cstjean.pokeledger.ui.addcard

import androidx.lifecycle.SavedStateHandle
import ca.cstjean.pokeledger.domain.catalog.Finish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** The finish chosen on the card detail is the one the addition starts on (P2A26E1-147). */
@OptIn(ExperimentalCoroutinesApi::class)
class AddCardFinishStartTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() =
        AddCardViewModel(FakeCatalogRepository(), FakeInventoryRepository(), SavedStateHandle())

    @Test
    fun theFinishChosen_isPreselected() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.start(card(), "", Finish.REVERSE)
        advanceUntilIdle()

        assertEquals(AddStep.DETAILS, viewModel.state.value.step)
        assertEquals(Finish.REVERSE, viewModel.state.value.finish)
    }

    @Test
    fun aFinishTheCardDoesNotHave_fallsBackToTheUsualOne() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.start(card(finishes = listOf(Finish.NORMAL, Finish.REVERSE)), "", Finish.HOLO)
        advanceUntilIdle()

        assertEquals(Finish.NORMAL, viewModel.state.value.finish)
    }
}
