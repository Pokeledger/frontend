package ca.cstjean.pokeledger.ui.addcard

import androidx.lifecycle.SavedStateHandle
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

/** The add flow started by the scan: on a picked card, or on the name that was read. */
@OptIn(ExperimentalCoroutinesApi::class)
class AddCardStartTest {
    private val catalog = FakeCatalogRepository()
    private val inventory = FakeInventoryRepository()
    private val eevee = card()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): AddCardViewModel {
        val viewModel = AddCardViewModel(catalog, inventory, SavedStateHandle())
        advanceUntilIdle()
        return viewModel
    }

    @Test
    fun aPickedCard_opensTheFinishAndQuantityStep_withoutAddingAnything() = runTest {
        val viewModel = viewModel()

        viewModel.start(eevee, "")
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(AddStep.DETAILS, state.step)
        assertEquals(eevee, state.selected)
        assertEquals(Finish.NORMAL, state.finish)
        assertEquals("1", state.quantityText)
        assertTrue(inventory.additions.isEmpty())
    }

    @Test
    fun addingTheCandidateOfTheScan_declaresAScannedAcquisition() = runTest {
        inventory.addResult = AddResult.Success(Possession("p1", eevee, Finish.NORMAL, 1))
        val viewModel = viewModel()
        viewModel.start(eevee, "", fromScan = true)
        advanceUntilIdle()

        viewModel.confirm()
        advanceUntilIdle()

        assertTrue(inventory.additions.single().scanned)
    }

    @Test
    fun aCardFoundBySearchingAfterTheScan_isNotAScannedAcquisition() = runTest {
        inventory.addResult = AddResult.Success(Possession("p1", eevee, Finish.NORMAL, 1))
        val viewModel = viewModel()
        viewModel.start(null, "Eevee", fromScan = true)
        advanceUntilIdle()

        viewModel.selectCard(eevee)
        viewModel.confirm()
        advanceUntilIdle()

        assertFalse(inventory.additions.single().scanned)
    }

    @Test
    fun aCardOpenedOutsideTheScan_isNotAScannedAcquisition() = runTest {
        inventory.addResult = AddResult.Success(Possession("p1", eevee, Finish.NORMAL, 1))
        val viewModel = viewModel()
        viewModel.start(eevee, "")
        advanceUntilIdle()

        viewModel.confirm()
        advanceUntilIdle()

        assertFalse(inventory.additions.single().scanned)
    }

    @Test
    fun backFromAPickedCard_leavesTheFlow_towardTheScan() = runTest {
        val viewModel = viewModel()
        viewModel.start(eevee, "")

        assertFalse(viewModel.onBack())
        assertEquals(AddStep.DETAILS, viewModel.state.value.step)
    }

    @Test
    fun withoutScan_backFromDetailsStillGoesToTheSearch() = runTest {
        val viewModel = viewModel()
        viewModel.selectCard(eevee)

        assertTrue(viewModel.onBack())
        assertEquals(AddStep.SEARCH, viewModel.state.value.step)
    }

    @Test
    fun aNameFromTheScan_prefillsTheSearch_andSearchesIt() = runTest {
        val viewModel = viewModel()

        viewModel.start(null, "Eevee")
        advanceUntilIdle()

        assertEquals("Eevee", viewModel.state.value.query)
        assertEquals("Eevee" to 1, catalog.searches.last())
        assertEquals(AddStep.SEARCH, viewModel.state.value.step)
        assertTrue(inventory.additions.isEmpty())
    }

    @Test
    fun withNothingFromTheScan_theFlowStartsAsUsual() = runTest {
        val viewModel = viewModel()
        val searches = catalog.searches.size

        viewModel.start(null, "  ")
        advanceUntilIdle()

        assertEquals("", viewModel.state.value.query)
        assertEquals(searches, catalog.searches.size)
        assertNull(viewModel.state.value.selected)
    }

    @Test
    fun theStart_happensOnlyOnce_soARotationKeepsTheUsersInput() = runTest {
        val viewModel = viewModel()
        viewModel.start(eevee, "")
        viewModel.selectFinish(Finish.HOLO)
        viewModel.onQuantityChange("7")

        viewModel.start(eevee, "")

        assertEquals(Finish.HOLO, viewModel.state.value.finish)
        assertEquals("7", viewModel.state.value.quantityText)
    }
}
