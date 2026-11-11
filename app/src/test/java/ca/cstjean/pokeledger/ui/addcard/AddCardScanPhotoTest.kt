package ca.cstjean.pokeledger.ui.addcard

import androidx.lifecycle.SavedStateHandle
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoResult
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.scan.OcrLine
import ca.cstjean.pokeledger.domain.scan.ScanPhotoHolder
import ca.cstjean.pokeledger.ui.scan.ScanViewModel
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
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The photo of the scan as the photo of the copy (P2A26E1-147): offered when the card comes from the scan,
 * sent only if the user checks it, after the card is added.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddCardScanPhotoTest {
    private val dispatcher = StandardTestDispatcher()
    private val inventory = FakeInventoryRepository().apply {
        addResult = AddResult.Success(Possession("p1", card(), Finish.NORMAL, 1))
    }
    private val photos = FakeCardPhotoRepository()
    private val holder = ScanPhotoHolder()
    private val photo = PhotoUpload(byteArrayOf(7), "image/jpeg")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() =
        AddCardViewModel(FakeCatalogRepository(), inventory, SavedStateHandle(), photos, holder)

    @Test
    fun theScanKeepsItsPhoto_untilTheNextPicture() = runTest(dispatcher) {
        val scan = ScanViewModel(FakeCatalogRepository(), holder)
        scan.onPermissionResult(granted = true, canAskAgain = true)
        scan.onPhoto(photo)
        assertNull(holder.photo.value)

        scan.beginCapture()
        scan.onPhoto(photo)
        assertSame(photo, holder.photo.value)
        scan.onRecognized(listOf(OcrLine("Eevee", 0.05f, 0.04f)))
        advanceUntilIdle()
        scan.scanAgain()
        assertNull(holder.photo.value)
    }

    @Test
    fun thePhoto_isOfferedFromTheScanOnly_andNeverChosenForTheUser() = runTest(dispatcher) {
        holder.keep(photo)

        val fromDetail = viewModel().also { it.start(card(), "", fromScan = false) }
        assertNull(fromDetail.state.value.scanPhoto)
        val fromScan = viewModel().also { it.start(card(), "", fromScan = true) }
        advanceUntilIdle()
        assertSame(photo, fromScan.state.value.scanPhoto)
        assertFalse(fromScan.state.value.useScanPhoto)

        fromScan.confirm()
        advanceUntilIdle()

        assertTrue(photos.uploads.isEmpty())
        assertTrue(fromScan.state.value.added != null)
    }

    @Test
    fun whenChosen_thePhotoIsSentForTheCopyAdded_beforeTheFlowCloses() = runTest(dispatcher) {
        holder.keep(photo)
        val viewModel = viewModel().also { it.start(card(), "", fromScan = true) }
        advanceUntilIdle()

        viewModel.onUseScanPhotoChange(true)
        viewModel.confirm()
        advanceUntilIdle()

        val added = inventory.additions.single()
        assertEquals(1, photos.uploads.size)
        assertSame(photo, photos.uploads.single().second)
        assertEquals("eevee", added.cardId)
        assertTrue(viewModel.state.value.added != null)
        assertNull(holder.photo.value)
    }

    @Test
    fun aPhotoThatFails_keepsTheCard_andCanBeRetriedOrSkipped() = runTest(dispatcher) {
        holder.keep(photo)
        photos.result = { _, _ -> PhotoResult.Failed(PhotoError.Request(RequestFailure.NETWORK)) }
        val viewModel = viewModel().also { it.start(card(), "", fromScan = true) }
        advanceUntilIdle()
        viewModel.onUseScanPhotoChange(true)

        viewModel.confirm()
        advanceUntilIdle()

        assertEquals(PhotoError.Request(RequestFailure.NETWORK), viewModel.state.value.photoError)
        assertNull(viewModel.state.value.added)
        assertEquals(1, inventory.additions.size)
        // The card is not added a second time.
        viewModel.confirm()
        advanceUntilIdle()
        assertEquals(1, inventory.additions.size)

        viewModel.retryPhoto()
        advanceUntilIdle()
        assertEquals(2, photos.uploads.size)
        viewModel.skipPhoto()
        assertTrue(viewModel.state.value.added != null)
        assertNull(viewModel.state.value.photoPendingFor)
    }

    @Test
    fun aRetriedPhotoThatWorks_closesTheFlow() = runTest(dispatcher) {
        holder.keep(photo)
        photos.result = { _, _ -> PhotoResult.Failed(PhotoError.TooLarge) }
        val viewModel = viewModel().also { it.start(card(), "", fromScan = true) }
        advanceUntilIdle()
        viewModel.onUseScanPhotoChange(true)
        viewModel.confirm()
        advanceUntilIdle()

        photos.result = null
        viewModel.retryPhoto()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.added != null)
        assertNull(viewModel.state.value.photoError)
    }
}
