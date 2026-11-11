@file:Suppress("TooManyFunctions") // The scan: its permission, camera, reading and candidates.

package ca.cstjean.pokeledger.ui.scan

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.MatchQuery
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.CardSummary
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/** Test tags of the scan screen. */
object ScanTags {
    const val BACK = "scan_back"
    const val PERMISSION = "scan_permission"
    const val PERMISSION_ALLOW = "scan_permission_allow"
    const val PERMISSION_DENIED = "scan_permission_denied"
    const val PERMISSION_SETTINGS = "scan_permission_settings"
    const val CAMERA = "scan_camera"
    const val CAPTURE = "scan_capture"
    const val PROBLEM = "scan_problem"
    const val BUSY = "scan_busy"
    const val READING = "scan_reading"
    const val FAILURE = "scan_failure"
    const val RETRY = "scan_retry"
    const val NO_MATCH = "scan_no_match"
    const val MORE = "scan_more"
    const val SCAN_AGAIN = "scan_again"
    const val MANUAL = "scan_manual"

    fun candidate(id: String) = "scan_candidate_$id"
}

/** Callbacks of [ScanScreen], grouped so the screen stays independent from the ViewModel. */
@Stable
@Suppress("LongParameterList") // One callback per button of the screen.
class ScanActions(
    val onBack: () -> Unit = {},
    val onAllowCamera: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onCapture: () -> Unit = {},
    val onSelect: (CatalogCard) -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onScanAgain: () -> Unit = {},
    val onManualSearch: () -> Unit = {}
)

/**
 * The scan screen. [camera] draws the live picture; the route gives the real camera, tests give a stand-in.
 * Whatever happens, the manual search stays one tap away.
 */
@Composable
fun ScanScreen(
    state: ScanUiState,
    actions: ScanActions,
    camera: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // « Retour » and the title on one line: the camera gets the room.
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = actions.onBack, modifier = Modifier.testTag(ScanTags.BACK)) {
                    Text(
                        text = stringResource(R.string.action_back),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Text(
                    text = stringResource(R.string.scan_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp).semantics { heading() }
                )
            }
            val showsCamera = state.stage == ScanStage.PREVIEW || state.stage == ScanStage.READING
            if (state.permission == CameraPermission.GRANTED && showsCamera) {
                // The camera takes the room left, so the capture button is always in view (P2A26E1-147).
                CameraPanel(state, actions, camera, Modifier.weight(1f))
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                ) {
                    if (state.permission == CameraPermission.GRANTED) {
                        ScanBody(state, actions)
                    } else {
                        PermissionPanel(state.permission, actions)
                    }
                }
            }
        }
    }
}

// The stages after the picture. The camera stages are drawn by the caller: one branch for both, so the
// camera stays composed while the picture is read (taking it out would cancel the picture being taken).
@Composable
private fun ScanBody(state: ScanUiState, actions: ScanActions) {
    when (state.stage) {
        ScanStage.MATCHING -> BusyPanel(R.string.scan_matching)
        ScanStage.RESULTS -> ResultsPanel(state, actions)
        ScanStage.PREVIEW, ScanStage.READING -> Unit
    }
}

// The explanation comes before the system dialog; a refusal keeps the manual search available.
@Composable
private fun PermissionPanel(permission: CameraPermission, actions: ScanActions) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag(ScanTags.PERMISSION)
    ) {
        Text(stringResource(R.string.scan_permission_explanation))
        if (permission != CameraPermission.UNKNOWN) {
            Text(
                text = stringResource(
                    if (permission == CameraPermission.BLOCKED) {
                        R.string.scan_permission_blocked
                    } else {
                        R.string.scan_permission_denied
                    }
                ),
                modifier = Modifier
                    .testTag(ScanTags.PERMISSION_DENIED)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        if (permission == CameraPermission.BLOCKED) {
            Button(
                onClick = actions.onOpenSettings,
                modifier = Modifier.fillMaxWidth().testTag(ScanTags.PERMISSION_SETTINGS)
            ) {
                Text(stringResource(R.string.scan_permission_settings))
            }
        } else {
            Button(
                onClick = actions.onAllowCamera,
                modifier = Modifier.fillMaxWidth().testTag(ScanTags.PERMISSION_ALLOW)
            ) {
                Text(stringResource(R.string.scan_permission_allow))
            }
        }
        ManualSearchButton(actions)
    }
}

@Composable
private fun CameraPanel(
    state: ScanUiState,
    actions: ScanActions,
    camera: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CameraContent(state, actions, camera)
    }
}

@Composable
private fun ColumnScope.CameraContent(
    state: ScanUiState,
    actions: ScanActions,
    camera: @Composable (Modifier) -> Unit
) {
    val reading = state.stage == ScanStage.READING
    val problem = state.problem
    if (reading) {
        BusyPanel(R.string.scan_reading)
    } else {
        Text(stringResource(R.string.scan_hint), style = MaterialTheme.typography.bodyLarge)
    }
    if (!reading && problem != null) {
        ErrorBanner(
            text = stringResource(problemMessage(problem)),
            modifier = Modifier.testTag(ScanTags.PROBLEM)
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .clip(RoundedCornerShape(12.dp))
            .testTag(ScanTags.CAMERA)
    ) {
        camera(Modifier.fillMaxSize())
        // A frame in the shape of a card helps keep a single card in view.
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(16.dp)
                .fillMaxHeight()
                .aspectRatio(ScanLayout.CARD_RATIO)
                .border(2.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(12.dp))
        )
    }
    if (!reading) {
        Button(
            onClick = actions.onCapture,
            enabled = problem != ScanProblem.CAMERA_UNAVAILABLE,
            modifier = Modifier.fillMaxWidth().testTag(ScanTags.CAPTURE)
        ) {
            Text(stringResource(R.string.scan_capture))
        }
        ManualSearchButton(actions)
    }
}

@Composable
private fun BusyPanel(@StringRes message: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .testTag(ScanTags.BUSY)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
        Text(stringResource(message))
    }
}

@Composable
private fun ResultsPanel(state: ScanUiState, actions: ScanActions) {
    state.reading?.let { ReadingSummary(it) }
    val failure = state.failure
    if (failure != null) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.testTag(ScanTags.FAILURE)
        ) {
            ErrorBanner(stringResource(requestFailureMessage(failure)))
            OutlinedButton(
                onClick = if (state.candidates.isEmpty()) actions.onRetry else actions.onLoadMore,
                modifier = Modifier.testTag(ScanTags.RETRY)
            ) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }
    if (state.noMatch) {
        Text(
            text = stringResource(R.string.scan_no_match),
            modifier = Modifier
                .testTag(ScanTags.NO_MATCH)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
    } else if (state.candidates.isNotEmpty()) {
        Text(
            text = stringResource(R.string.scan_candidates_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )
    }
    state.candidates.forEach { card -> Candidate(card, onSelect = { actions.onSelect(card) }) }
    if (state.hasMore) {
        BusyButton(
            text = stringResource(R.string.scan_more),
            busyText = stringResource(R.string.add_search_loading),
            busy = state.isLoadingMore,
            onClick = actions.onLoadMore,
            modifier = Modifier.testTag(ScanTags.MORE)
        )
    }
    OutlinedButton(
        onClick = actions.onScanAgain,
        modifier = Modifier.fillMaxWidth().testTag(ScanTags.SCAN_AGAIN)
    ) {
        Text(stringResource(R.string.scan_again))
    }
    ManualSearchButton(actions)
}

@Composable
private fun ManualSearchButton(actions: ScanActions) {
    OutlinedButton(
        onClick = actions.onManualSearch,
        modifier = Modifier.fillMaxWidth().testTag(ScanTags.MANUAL)
    ) {
        Text(stringResource(R.string.scan_manual))
    }
}

// What the OCR read, said as a reading and not as a recognized card: the user checks it.
@Composable
private fun ReadingSummary(reading: MatchQuery) {
    val parts = listOfNotNull(
        reading.name,
        reading.collectorNumber,
        reading.pokedexNumber?.let { stringResource(R.string.scan_reading_pokedex, it) }
    )
    if (parts.isEmpty()) return
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.testTag(ScanTags.READING)
    ) {
        Text(
            text = stringResource(R.string.scan_reading_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(text = parts.joinToString(" · "), style = MaterialTheme.typography.titleMedium)
    }
}

// A candidate shows what tells variants apart: name, number, set, rarity and the picture.
@Composable
private fun Candidate(card: CatalogCard, onSelect: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(ScanTags.candidate(card.id))
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable(
                    onClickLabel = stringResource(R.string.add_pick_card, card.name),
                    role = Role.Button,
                    onClick = onSelect
                )
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            CardImage(card.imageUrl, card.name, Modifier.width(ScanLayout.IMAGE_WIDTH))
            CardSummary(card, Modifier.weight(1f))
        }
    }
}

private fun problemMessage(problem: ScanProblem): Int = when (problem) {
    ScanProblem.NO_TEXT -> R.string.scan_problem_no_text
    ScanProblem.UNREADABLE -> R.string.scan_problem_unreadable
    ScanProblem.CAPTURE_FAILED -> R.string.scan_problem_capture_failed
    ScanProblem.CAMERA_UNAVAILABLE -> R.string.scan_problem_camera_unavailable
}

private object ScanLayout {
    const val CARD_RATIO = 5f / 7f
    val IMAGE_WIDTH = 72.dp
}
