package ca.cstjean.pokeledger.ui.scan

import ca.cstjean.pokeledger.domain.catalog.MatchQuery
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.scan.OcrLine
import ca.cstjean.pokeledger.domain.scan.ScanPhotoHolder
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.addcard.card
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

@OptIn(ExperimentalCoroutinesApi::class)
class ScanViewModelTest {
    private val catalog = FakeCatalogRepository()
    private val eeveeLines = listOf(
        OcrLine("Eevee", 0.05f, 0.04f),
        OcrLine("No. 133 Evolution Pokémon", 0.5f, 0.02f),
        OcrLine("133/165", 0.95f, 0.02f)
    )
    private val eeveeQuery = MatchQuery("Eevee", "133/165")

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun granted() = ScanViewModel(catalog).also { it.onPermissionResult(true, true) }

    @Test
    fun interruptedCaptureCallbacksCannotAffectTheNextCapture() = runTest {
        val photos = ScanPhotoHolder()
        val viewModel = ScanViewModel(catalog, photos)
        viewModel.onPermissionResult(true, true)
        assertTrue(viewModel.beginCapture())
        val old = viewModel.captureId
        viewModel.onCaptureFailed()
        assertTrue(viewModel.beginCapture())
        val current = viewModel.captureId
        val photo = PhotoUpload(byteArrayOf(1), "image/jpeg")
        viewModel.onPhoto(photo, old)
        viewModel.onRecognized(eeveeLines, old)
        viewModel.onCaptureFailed(old)
        advanceUntilIdle()
        assertNull(photos.photo.value)
        assertTrue(catalog.matched.isEmpty())
        assertEquals(ScanStage.READING, viewModel.state.value.stage)
        viewModel.onPhoto(photo, current)
        viewModel.onRecognized(eeveeLines, current)
        advanceUntilIdle()
        assertEquals(photo, photos.photo.value)
        assertEquals(listOf(eeveeQuery to 1), catalog.matched)
    }

    private fun page(count: Int, page: Int = 1, total: Int = count) = SearchResult.Success(
        PagedResult((1..count).map { card("c$page-$it", "Card $it") }, page, total)
    )

    private fun TestScope.readEevee(viewModel: ScanViewModel) {
        assertTrue(viewModel.beginCapture())
        viewModel.onRecognized(eeveeLines)
        advanceUntilIdle()
    }

    @Test
    fun theScanStartsWithoutPermissionAndNoAutomaticRequest() {
        val state = ScanViewModel(catalog).state.value

        assertEquals(CameraPermission.UNKNOWN, state.permission)
        assertEquals(ScanStage.PREVIEW, state.stage)
    }

    @Test
    fun aGrantedPermission_opensTheCamera() {
        val viewModel = ScanViewModel(catalog)
        viewModel.onPermissionResult(granted = true, canAskAgain = true)

        assertEquals(CameraPermission.GRANTED, viewModel.state.value.permission)
    }

    @Test
    fun aRefusal_isDeniedOrBlockedDependingOnTheRationale() {
        val viewModel = ScanViewModel(catalog)

        viewModel.onPermissionResult(granted = false, canAskAgain = true)
        assertEquals(CameraPermission.DENIED, viewModel.state.value.permission)
        viewModel.onPermissionResult(granted = false, canAskAgain = false)
        assertEquals(CameraPermission.BLOCKED, viewModel.state.value.permission)
    }

    @Test
    fun theCameraCannotBeUsedWithoutPermission() {
        val viewModel = ScanViewModel(catalog)
        viewModel.onPermissionResult(granted = false, canAskAgain = true)

        assertFalse(viewModel.beginCapture())
        assertEquals(ScanStage.PREVIEW, viewModel.state.value.stage)
    }

    @Test
    fun aPermissionGrantedInTheSettings_isSeenOnReturn() {
        val viewModel = ScanViewModel(catalog)
        viewModel.onPermissionResult(granted = false, canAskAgain = false)

        viewModel.onPermissionChecked(granted = true)

        assertEquals(CameraPermission.GRANTED, viewModel.state.value.permission)
    }

    @Test
    fun aPermissionRevokedInTheSettings_asksAgain_butADenialIsKept() {
        val viewModel = granted()
        viewModel.onPermissionChecked(granted = false)
        assertEquals(CameraPermission.UNKNOWN, viewModel.state.value.permission)

        viewModel.onPermissionResult(granted = false, canAskAgain = false)
        viewModel.onPermissionChecked(granted = false)
        assertEquals(CameraPermission.BLOCKED, viewModel.state.value.permission)
    }

    @Test
    fun aDoubleTapOnCapture_takesOnePicture() {
        val viewModel = granted()

        assertTrue(viewModel.beginCapture())
        assertFalse(viewModel.beginCapture())
        assertEquals(ScanStage.READING, viewModel.state.value.stage)
    }

    @Test
    fun whatWasRead_isSentToTheMatchService_andShownAsAReading() = runTest {
        val viewModel = granted()
        catalog.matchResult = page(2)

        readEevee(viewModel)

        assertEquals(listOf(eeveeQuery to 1), catalog.matched)
        val state = viewModel.state.value
        assertEquals(ScanStage.RESULTS, state.stage)
        assertEquals(eeveeQuery, state.reading)
        assertEquals(2, state.candidates.size)
        assertFalse(state.noMatch)
    }

    @Test
    fun whileMatching_theStageIsMatching() = runTest {
        val viewModel = granted()
        catalog.holdMatch()

        viewModel.beginCapture()
        viewModel.onRecognized(eeveeLines)
        advanceUntilIdle()
        assertEquals(ScanStage.MATCHING, viewModel.state.value.stage)

        catalog.answerMatch(page(1))
        advanceUntilIdle()
        assertEquals(ScanStage.RESULTS, viewModel.state.value.stage)
    }

    @Test
    fun aBlankPicture_offersToScanAgain_withoutCallingTheServer() = runTest {
        val viewModel = granted()
        viewModel.beginCapture()

        viewModel.onRecognized(emptyList())
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(ScanStage.PREVIEW, state.stage)
        assertEquals(ScanProblem.NO_TEXT, state.problem)
        assertTrue(catalog.matched.isEmpty())
        assertTrue(viewModel.beginCapture())
    }

    @Test
    fun textWithoutAName_isUnreadable() = runTest {
        val viewModel = granted()
        viewModel.beginCapture()

        viewModel.onRecognized(listOf(OcrLine("12 34 56", 0.1f, 0.03f), OcrLine("99", 0.2f, 0.03f)))
        advanceUntilIdle()

        assertEquals(ScanProblem.UNREADABLE, viewModel.state.value.problem)
        assertTrue(catalog.matched.isEmpty())
    }

    @Test
    fun aFailedOrInterruptedCapture_goesBackToTheCamera() {
        val viewModel = granted()
        viewModel.beginCapture()

        viewModel.onCaptureFailed()

        assertEquals(ScanStage.PREVIEW, viewModel.state.value.stage)
        assertEquals(ScanProblem.CAPTURE_FAILED, viewModel.state.value.problem)
    }

    @Test
    fun aFailureWithoutPictureInProgress_changesNothing() {
        val viewModel = granted()

        viewModel.onCaptureFailed()

        assertNull(viewModel.state.value.problem)
    }

    @Test
    fun aReadingThatArrivesAfterAnInterruption_isDropped() = runTest {
        val viewModel = granted()
        viewModel.beginCapture()
        viewModel.onCaptureFailed()

        viewModel.onRecognized(eeveeLines)
        advanceUntilIdle()

        assertTrue(catalog.matched.isEmpty())
        assertEquals(ScanStage.PREVIEW, viewModel.state.value.stage)
    }

    @Test
    fun aCameraThatCannotStart_isReported() {
        val viewModel = granted()

        viewModel.onCameraUnavailable()

        assertEquals(ScanProblem.CAMERA_UNAVAILABLE, viewModel.state.value.problem)
    }

    @Test
    fun noMatch_isNotAnError_andKeepsTheReadName() = runTest {
        val viewModel = granted()
        catalog.matchResult = page(0)

        readEevee(viewModel)

        val state = viewModel.state.value
        assertTrue(state.noMatch)
        assertEquals("Eevee", state.reading?.name)
        assertNull(state.failure)
    }

    @Test
    fun theFirstTenCandidatesComeFirst_andMoreAreOneTapAway() = runTest {
        val viewModel = granted()
        catalog.matchResult = page(count = 10, page = 1, total = 23)

        readEevee(viewModel)
        assertEquals(10, viewModel.state.value.candidates.size)
        assertTrue(viewModel.state.value.hasMore)

        catalog.matchResult = page(count = 10, page = 2, total = 23)
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(20, viewModel.state.value.candidates.size)
        assertEquals(listOf(eeveeQuery to 1, eeveeQuery to 2), catalog.matched)

        catalog.matchResult = page(count = 3, page = 3, total = 23)
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(23, viewModel.state.value.candidates.size)
        assertFalse(viewModel.state.value.hasMore)
    }

    @Test
    fun loadMore_ignoresRepeatedTaps_andWhenThereIsNothingMore() = runTest {
        val viewModel = granted()
        viewModel.loadMore()
        catalog.matchResult = page(count = 10, total = 20)
        readEevee(viewModel)
        catalog.holdMatch()

        viewModel.loadMore()
        viewModel.loadMore()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoadingMore)
        catalog.answerMatch(page(count = 10, page = 2, total = 20))
        advanceUntilIdle()

        assertEquals(2, catalog.matched.size)
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(2, catalog.matched.size)
    }

    @Test
    fun aFailedLoadMore_keepsTheCandidates_andCanBeRetried() = runTest {
        val viewModel = granted()
        catalog.matchResult = page(count = 10, total = 20)
        readEevee(viewModel)

        catalog.matchResult = SearchResult.Failed(RequestFailure.NETWORK)
        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(10, state.candidates.size)
        assertEquals(RequestFailure.NETWORK, state.failure)
        assertFalse(state.isLoadingMore)

        catalog.matchResult = page(count = 10, page = 2, total = 20)
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(20, viewModel.state.value.candidates.size)
        assertNull(viewModel.state.value.failure)
    }

    @Test
    fun aFailedMatch_showsTheError_notAnEmptyResult() = runTest {
        val viewModel = granted()
        catalog.matchResult = SearchResult.Failed(RequestFailure.SERVER)

        readEevee(viewModel)

        val state = viewModel.state.value
        assertEquals(RequestFailure.SERVER, state.failure)
        assertFalse(state.noMatch)
    }

    @Test
    fun retryMatch_asksAgainWithTheSameReading() = runTest {
        val viewModel = granted()
        catalog.matchResult = SearchResult.Failed(RequestFailure.TOO_MANY_REQUESTS)
        readEevee(viewModel)

        catalog.matchResult = page(1)
        viewModel.retryMatch()
        advanceUntilIdle()

        assertEquals(listOf(eeveeQuery to 1, eeveeQuery to 1), catalog.matched)
        assertNull(viewModel.state.value.failure)
        assertEquals(1, viewModel.state.value.candidates.size)
    }

    @Test
    fun retryMatch_doesNothingWithoutAReading() = runTest {
        val viewModel = granted()

        viewModel.retryMatch()
        advanceUntilIdle()

        assertTrue(catalog.matched.isEmpty())
    }

    @Test
    fun scanAgain_clearsTheResults_butKeepsThePermission() = runTest {
        val viewModel = granted()
        catalog.matchResult = page(2)
        readEevee(viewModel)

        viewModel.scanAgain()

        val state = viewModel.state.value
        assertEquals(ScanStage.PREVIEW, state.stage)
        assertEquals(CameraPermission.GRANTED, state.permission)
        assertTrue(state.candidates.isEmpty())
        assertNull(state.reading)
    }

    @Test
    fun anAnswerThatArrivesAfterScanningAgain_isDropped() = runTest {
        val viewModel = granted()
        catalog.holdMatch()
        viewModel.beginCapture()
        viewModel.onRecognized(eeveeLines)
        advanceUntilIdle()

        viewModel.scanAgain()
        catalog.answerMatch(page(3))
        advanceUntilIdle()

        assertEquals(ScanStage.PREVIEW, viewModel.state.value.stage)
        assertTrue(viewModel.state.value.candidates.isEmpty())
    }

    @Test
    fun loadMore_doesNothingOutsideTheResults() = runTest {
        val viewModel = granted()
        val calls = catalog.matched.size

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(calls, catalog.matched.size)
        assertFalse(viewModel.state.value.isLoadingMore)
    }
}
