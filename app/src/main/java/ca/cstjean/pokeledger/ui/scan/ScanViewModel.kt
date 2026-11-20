package ca.cstjean.pokeledger.ui.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.MatchQuery
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.scan.CardTextParser
import ca.cstjean.pokeledger.domain.scan.OcrLine
import ca.cstjean.pokeledger.domain.scan.ScanPhotoHolder
import ca.cstjean.pokeledger.domain.scan.ScanReading
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Scan of one physical card: camera permission, picture, OCR reading, then the candidates of the
 * catalog. This ViewModel has no access to the inventory: scanning never adds a possession (RM-SCN-08);
 * the user picks a card and the add flow asks for the finish and the quantity.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // One flow, many small user actions.
class ScanViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    /** The photo of the scan, offered to the add flow as the photo of the copy. */
    private val scanPhotos: ScanPhotoHolder = ScanPhotoHolder()
) : ViewModel() {
    private val mutableState = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = mutableState.asStateFlow()

    private var matchJob: Job? = null
    var captureId: Long = 0
        private set

    init {
        // A new visit of the scan: the photo of a previous one is never offered (another card, or another
        // account on the same phone).
        scanPhotos.clear()
    }

    /** Records the permission seen at start or after a return from the settings. */
    fun onPermissionChecked(granted: Boolean) {
        if (granted) {
            mutableState.update { it.copy(permission = CameraPermission.GRANTED) }
        } else if (mutableState.value.permission == CameraPermission.GRANTED) {
            // Revoked in the settings while the app was in the background.
            mutableState.update { it.copy(permission = CameraPermission.UNKNOWN) }
        }
    }

    /** Result of the system dialog. [canAskAgain] is false after a refusal that cannot be repeated. */
    fun onPermissionResult(granted: Boolean, canAskAgain: Boolean) {
        val permission = when {
            granted -> CameraPermission.GRANTED
            canAskAgain -> CameraPermission.DENIED
            else -> CameraPermission.BLOCKED
        }
        mutableState.update { it.copy(permission = permission, problem = null) }
    }

    /**
     * Called when the user presses the capture button. Returns false when a picture is already being
     * handled, so a double tap takes one picture only.
     */
    fun beginCapture(): Boolean {
        val current = mutableState.value
        if (current.permission != CameraPermission.GRANTED || current.stage != ScanStage.PREVIEW) {
            return false
        }
        // A new picture: the photo of the previous one is never offered for this card.
        captureId++
        scanPhotos.clear()
        mutableState.update { it.copy(stage = ScanStage.READING, problem = null) }
        return true
    }

    /**
     * The photo of the picture being read, ready to send ([photo] is null when it could not be prepared). Kept
     * in memory for the add flow; a photo that arrives after the user left the reading is dropped.
     */
    fun onPhoto(photo: PhotoUpload?, capture: Long = captureId) {
        if (capture != captureId || mutableState.value.stage == ScanStage.PREVIEW) return
        scanPhotos.keep(photo)
    }

    /** The OCR finished: [lines] is everything it read. A result that arrives late is dropped. */
    fun onRecognized(lines: List<OcrLine>, capture: Long = captureId) {
        if (capture != captureId || mutableState.value.stage != ScanStage.READING) return
        when (val reading = CardTextParser.read(lines)) {
            ScanReading.NoText -> backToPreview(ScanProblem.NO_TEXT)
            ScanReading.Unreadable -> backToPreview(ScanProblem.UNREADABLE)
            is ScanReading.Read -> match(reading.query)
        }
    }

    /** The picture or the OCR failed, or the app was interrupted while reading. */
    fun onCaptureFailed(capture: Long = captureId) {
        if (capture != captureId) return
        if (mutableState.value.stage == ScanStage.READING) backToPreview(ScanProblem.CAPTURE_FAILED)
    }

    fun onCameraUnavailable() {
        captureId++
        mutableState.update {
            it.copy(stage = ScanStage.PREVIEW, problem = ScanProblem.CAMERA_UNAVAILABLE)
        }
    }

    private fun backToPreview(problem: ScanProblem) {
        captureId++
        mutableState.update { it.copy(stage = ScanStage.PREVIEW, problem = problem) }
    }

    private fun match(query: MatchQuery) {
        matchJob?.cancel()
        mutableState.update {
            it.copy(
                stage = ScanStage.MATCHING,
                reading = query,
                candidates = emptyList(),
                page = 0,
                hasMore = false,
                failure = null
            )
        }
        matchJob = viewModelScope.launch {
            when (val result = catalog.match(query, FIRST_PAGE)) {
                is SearchResult.Success -> mutableState.update {
                    it.copy(
                        stage = ScanStage.RESULTS,
                        candidates = result.cards.items,
                        page = result.cards.page,
                        hasMore = result.cards.hasMore
                    )
                }

                is SearchResult.Failed ->
                    mutableState.update {
                        it.copy(stage = ScanStage.RESULTS, failure = result.failure)
                    }
            }
        }
    }

    /** Asks the match again after a failure. */
    fun retryMatch() {
        val query = mutableState.value.reading ?: return
        if (mutableState.value.stage == ScanStage.RESULTS) match(query)
    }

    /** Shows the candidates after the first ones ("Plus…"): there is no ceiling on their number. */
    fun loadMore() {
        val current = mutableState.value
        val query = current.reading
        if (query == null || current.stage != ScanStage.RESULTS) return
        if (!current.hasMore || current.isLoadingMore) return
        mutableState.update { it.copy(isLoadingMore = true, failure = null) }
        matchJob = viewModelScope.launch {
            when (val result = catalog.match(query, current.page + 1)) {
                is SearchResult.Success -> mutableState.update {
                    it.copy(
                        candidates = it.candidates + result.cards.items,
                        page = result.cards.page,
                        hasMore = result.cards.hasMore,
                        isLoadingMore = false
                    )
                }

                is SearchResult.Failed ->
                    mutableState.update { it.copy(isLoadingMore = false, failure = result.failure) }
            }
        }
    }

    /** Back to the camera for another card. The permission is kept. */
    fun scanAgain() {
        captureId++
        matchJob?.cancel()
        scanPhotos.clear()
        mutableState.update { ScanUiState(permission = it.permission, stage = ScanStage.PREVIEW) }
    }

    private companion object {
        const val FIRST_PAGE = 1
    }
}
