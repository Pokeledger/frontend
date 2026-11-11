package ca.cstjean.pokeledger.ui.card

import androidx.lifecycle.SavedStateHandle
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoResult
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.FakeCardPhotoRepository
import ca.cstjean.pokeledger.ui.addcard.card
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

/** The photo of a copy (P2A26E1-147): nothing is shown as done before the server answered. */
@OptIn(ExperimentalCoroutinesApi::class)
class CardPhotoViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeCardPhotoRepository()
    private val saved = SavedStateHandle()
    private val holo = Possession("p1", card(), Finish.HOLO, 1)
    private val photo = PhotoUpload(byteArrayOf(1), "image/jpeg")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = CardPhotoViewModel(repository, saved)

    @Test
    fun aPhotoTaken_isSentForTheCopyOfTheMenu_thenCounted() = runTest(dispatcher) {
        val viewModel = viewModel()
        repository.hold()

        viewModel.choose(holo)
        assertEquals(holo, viewModel.state.value.choosing)
        viewModel.startPicking()
        assertNull(viewModel.state.value.choosing)
        assertEquals("p1", viewModel.state.value.pendingFor)
        viewModel.send(photo)
        advanceUntilIdle()
        assertEquals("p1", viewModel.state.value.sendingFor)
        assertNull(viewModel.state.value.outcome)
        // A second request waits for the first one.
        viewModel.choose(holo)
        assertNull(viewModel.state.value.choosing)

        repository.answer(PhotoResult.Success(holo.copy(photoUrl = "https://p/1.jpg")))
        advanceUntilIdle()

        assertEquals(listOf("p1"), repository.uploads.map { it.first })
        assertEquals(PhotoOutcome.SENT, viewModel.state.value.outcome)
        assertEquals(1, viewModel.state.value.completed)
        assertFalse(viewModel.state.value.isSending)
        viewModel.clearMessage()
        assertNull(viewModel.state.value.outcome)
    }

    @Test
    fun theCopyOfTheCamera_survivesTheEndOfTheProcess() = runTest(dispatcher) {
        val before = viewModel()
        before.choose(holo)
        before.startPicking()

        // Android stopped the app while the camera was open: a new ViewModel, the same saved state.
        val after = viewModel()
        assertEquals("p1", after.state.value.pendingFor)
        after.send(photo)
        advanceUntilIdle()

        assertEquals(listOf("p1"), repository.uploads.map { it.first })
        assertNull(viewModel().state.value.pendingFor)
    }

    @Test
    fun aPictureForNoCopy_isReported_neverDroppedSilently() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.send(photo)

        assertEquals(PhotoError.Unreadable, viewModel.state.value.error)
        assertTrue(repository.uploads.isEmpty())
    }

    @Test
    fun removingThePhoto_bringsTheOriginalPictureBack() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.choose(holo.copy(photoUrl = "https://p/1.jpg"))
        viewModel.removePhoto()
        advanceUntilIdle()

        assertEquals(listOf("p1"), repository.removals)
        assertEquals(PhotoOutcome.REMOVED, viewModel.state.value.outcome)
        assertEquals(1, viewModel.state.value.completed)
    }

    @Test
    fun aCopy_canBeTheOneShownInTheInventory() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.showInInventory(holo)
        advanceUntilIdle()

        assertEquals(listOf("p1"), repository.covers)
        assertEquals(PhotoOutcome.COVER, viewModel.state.value.outcome)
        assertEquals(1, viewModel.state.value.completed)
    }

    @Test
    fun theFailures_haveTheirMessage_andAGoneCopyIsReadAgain() = runTest(dispatcher) {
        val viewModel = viewModel()
        repository.result =
            { _, _ -> PhotoResult.Failed(PhotoError.Request(RequestFailure.NETWORK)) }

        viewModel.choose(holo)
        viewModel.startPicking()
        viewModel.send(photo)
        advanceUntilIdle()
        assertEquals(PhotoError.Request(RequestFailure.NETWORK), viewModel.state.value.error)
        assertEquals(0, viewModel.state.value.completed)

        repository.result = { _, _ -> PhotoResult.Failed(PhotoError.NotFound) }
        viewModel.choose(holo)
        assertNull(viewModel.state.value.error)
        viewModel.startPicking()
        viewModel.send(photo)
        advanceUntilIdle()
        assertEquals(PhotoError.NotFound, viewModel.state.value.error)
        assertEquals(1, viewModel.state.value.completed)
    }

    @Test
    fun aRefusedPermission_orNothingChosen_sendsNothing() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.choose(holo)
        viewModel.startPicking()
        viewModel.cancelPicking()
        viewModel.dismiss()
        viewModel.removePhoto()
        viewModel.choose(holo)
        viewModel.startPicking()
        viewModel.fail(PhotoError.PermissionDenied)
        advanceUntilIdle()

        assertTrue(repository.uploads.isEmpty() && repository.removals.isEmpty())
        assertEquals(PhotoError.PermissionDenied, viewModel.state.value.error)
        assertNull(viewModel.state.value.pendingFor)
        assertNull(viewModel().state.value.pendingFor)
    }
}
