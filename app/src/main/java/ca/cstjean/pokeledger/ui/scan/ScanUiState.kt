package ca.cstjean.pokeledger.ui.scan

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.MatchQuery
import ca.cstjean.pokeledger.domain.common.RequestFailure

/** Camera permission as the scan screen knows it. */
enum class CameraPermission {
    /** Not asked yet: the screen explains why the camera is needed first. */
    UNKNOWN,
    GRANTED,

    /** Refused once: asking again is still possible. */
    DENIED,

    /** Refused for good: only the system settings can grant it. */
    BLOCKED
}

enum class ScanStage {
    /** The camera is live and waits for the user to take the picture. */
    PREVIEW,

    /** The picture is being read by the OCR. */
    READING,

    /** What was read is being matched with the catalog. */
    MATCHING,

    /** Candidates, or the absence of any, are shown. */
    RESULTS
}

/** Why a picture could not be used. The user can scan again or search by hand in every case. */
enum class ScanProblem {
    /** Nothing readable: blurred, dark or empty picture. */
    NO_TEXT,

    /** Some text, but no card name to search with. */
    UNREADABLE,

    /** The picture was interrupted or the OCR failed. */
    CAPTURE_FAILED,

    /** The camera cannot be used on this phone right now. */
    CAMERA_UNAVAILABLE
}

data class ScanUiState(
    val permission: CameraPermission = CameraPermission.UNKNOWN,
    val stage: ScanStage = ScanStage.PREVIEW,
    val problem: ScanProblem? = null,
    /** What the OCR read on the card. It is only a reading: nothing says it is the right card. */
    val reading: MatchQuery? = null,
    val candidates: List<CatalogCard> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val failure: RequestFailure? = null
) {
    /** True once the match answered with no card at all. */
    val noMatch: Boolean
        get() = stage == ScanStage.RESULTS && failure == null && candidates.isEmpty()
}
