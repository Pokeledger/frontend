package ca.cstjean.pokeledger.ui.scan

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.MatchQuery
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.common.CardImageTags
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The scan screen with a stand-in for the camera: every state a user can reach. */
@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en")
class ScanScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions = ScanActions(
        onBack = { calls += "back" },
        onAllowCamera = { calls += "allow" },
        onOpenSettings = { calls += "settings" },
        onCapture = { calls += "capture" },
        onSelect = { calls += "select ${it.id}" },
        onLoadMore = { calls += "more" },
        onRetry = { calls += "retry" },
        onScanAgain = { calls += "again" },
        onManualSearch = { calls += "manual" }
    )

    private fun show(state: ScanUiState) {
        composeRule.setContent {
            PokeLedgerTheme {
                ScanScreen(
                    state = state,
                    actions = actions,
                    camera = { Box(it) { Text("camera stand-in") } }
                )
            }
        }
    }

    private val granted = ScanUiState(permission = CameraPermission.GRANTED)

    private fun tag(tag: String) = composeRule.onNodeWithTag(tag)

    // --- Permission ---

    @Test
    fun beforeAnyRequest_theCameraIsExplained_andTheManualSearchIsThere() {
        show(ScanUiState())

        tag(ScanTags.PERMISSION).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "La caméra sert",
            substring = true
        ).performScrollTo().assertIsDisplayed()
        tag(ScanTags.PERMISSION_DENIED).assertDoesNotExist()
        tag(ScanTags.CAMERA).assertDoesNotExist()
        tag(ScanTags.PERMISSION_ALLOW).performScrollTo().performClick()
        tag(ScanTags.MANUAL).performScrollTo().performClick()
        assertEquals(listOf("allow", "manual"), calls)
    }

    @Test
    fun aRefusal_keepsAUsableManualSearch_andAllowsAnotherTry() {
        show(ScanUiState(permission = CameraPermission.DENIED))

        tag(ScanTags.PERMISSION_DENIED).performScrollTo().assertIsDisplayed()
        tag(ScanTags.PERMISSION_SETTINGS).assertDoesNotExist()
        tag(ScanTags.PERMISSION_ALLOW).assertIsEnabled()
        tag(ScanTags.PERMISSION_ALLOW).performScrollTo().performClick()
        tag(ScanTags.MANUAL).performScrollTo().performClick()
        assertEquals(listOf("allow", "manual"), calls)
    }

    @Test
    fun aBlockedPermission_sendsToTheSettings_andStillAllowsTheManualSearch() {
        show(ScanUiState(permission = CameraPermission.BLOCKED))

        tag(ScanTags.PERMISSION_ALLOW).assertDoesNotExist()
        tag(ScanTags.PERMISSION_SETTINGS).performScrollTo().performClick()
        tag(ScanTags.MANUAL).performScrollTo().performClick()
        assertEquals(listOf("settings", "manual"), calls)
    }

    // --- Camera ---

    @Test
    fun theCamera_showsTheGuidanceAndTheCaptureButton() {
        show(granted)

        tag(ScanTags.CAMERA).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "une seule carte en anglais",
            substring = true
        ).performScrollTo().assertIsDisplayed()
        tag(ScanTags.PROBLEM).assertDoesNotExist()
        tag(ScanTags.CAPTURE).performScrollTo().performClick()
        tag(ScanTags.MANUAL).performScrollTo().performClick()
        assertEquals(listOf("capture", "manual"), calls)
    }

    private fun problemShows(problem: ScanProblem, text: String) {
        show(granted.copy(problem = problem))

        composeRule.onNodeWithText(text, substring = true).performScrollTo().assertIsDisplayed()
        tag(ScanTags.PROBLEM).performScrollTo().assertIsDisplayed()
        tag(ScanTags.MANUAL).performScrollTo().assertIsDisplayed()
        if (problem == ScanProblem.CAMERA_UNAVAILABLE) {
            tag(ScanTags.CAPTURE).assertIsNotEnabled()
        } else {
            tag(ScanTags.CAPTURE).assertIsEnabled()
        }
    }

    @Test
    fun blurredOrEmptyPicture_canBeRetried() =
        problemShows(ScanProblem.NO_TEXT, "Aucun texte lisible")

    @Test
    fun anUnreadableName_canBeRetried() = problemShows(ScanProblem.UNREADABLE, "n'a pas pu être lu")

    @Test
    fun anInterruptedReading_canBeRetried() =
        problemShows(ScanProblem.CAPTURE_FAILED, "interrompue")

    @Test
    fun aCameraThatCannotStart_leavesTheManualSearch() =
        problemShows(ScanProblem.CAMERA_UNAVAILABLE, "caméra n'est pas disponible")

    @Test
    fun whileReading_theCameraStays_butNothingCanBePressedAgain() {
        show(granted.copy(stage = ScanStage.READING))
        tag(ScanTags.BUSY).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Lecture de la carte",
            substring = true
        ).performScrollTo().assertIsDisplayed()
        // The camera has to stay: taking it out would cancel the picture being read.
        tag(ScanTags.CAMERA).assertExists()
        tag(ScanTags.CAPTURE).assertDoesNotExist()
        tag(ScanTags.MANUAL).assertDoesNotExist()
    }

    @Test
    fun theCamera_isNotRemovedWhenTheReadingStarts_onlyOnceItIsDone() {
        var state by mutableStateOf(granted)
        var created = 0
        var disposed = 0
        composeRule.setContent {
            PokeLedgerTheme {
                ScanScreen(
                    state = state,
                    actions = actions,
                    camera = {
                        DisposableEffect(Unit) {
                            created++
                            onDispose { disposed++ }
                        }
                        Box(it) { Text("camera stand-in") }
                    }
                )
            }
        }
        composeRule.waitForIdle()

        state = granted.copy(stage = ScanStage.READING)
        composeRule.waitForIdle()
        // Same camera view: not recreated, not disposed (it would unbind the camera).
        assertEquals(1, created)
        assertEquals(0, disposed)

        state = granted.copy(stage = ScanStage.PREVIEW, problem = ScanProblem.NO_TEXT)
        composeRule.waitForIdle()
        assertEquals(1, created)
        assertEquals(0, disposed)

        state = granted.copy(stage = ScanStage.READING)
        composeRule.waitForIdle()
        state = granted.copy(stage = ScanStage.MATCHING)
        composeRule.waitForIdle()
        // The picture was read: the camera can go.
        assertEquals(1, disposed)
    }

    @Test
    fun whileMatching_theMessageSaysSo() {
        show(granted.copy(stage = ScanStage.MATCHING))

        composeRule.onNodeWithText(
            "Recherche des correspondances",
            substring = true
        ).performScrollTo().assertIsDisplayed()
        tag(ScanTags.CAMERA).assertDoesNotExist()
    }

    // --- Results ---

    private fun results(
        candidates: List<ca.cstjean.pokeledger.domain.catalog.CatalogCard> = emptyList(),
        hasMore: Boolean = false,
        failure: RequestFailure? = null,
        reading: MatchQuery? = MatchQuery("Eevee", "133/165", 133)
    ) = granted.copy(
        stage = ScanStage.RESULTS,
        candidates = candidates,
        hasMore = hasMore,
        failure = failure,
        reading = reading
    )

    @Test
    fun candidates_showNameNumberSetAndAPictureStandIn_andAreChosenExplicitly() {
        show(
            results(
                listOf(
                    card("a", "Eevee"),
                    card("b", "Eevee").copy(collectorNumber = "075/191", setName = "Surging Sparks")
                )
            )
        )

        tag(ScanTags.READING).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Eevee · 133/165 · Pokédex n° 133"
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Lu sur la carte (à vérifier)"
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("133/165 · 151 · Common").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "075/191 · Surging Sparks · Common"
        ).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag(
            CardImageTags.PLACEHOLDER,
            useUnmergedTree = true
        ).assertCountEquals(2)
        tag(ScanTags.candidate("b")).performScrollTo().performClick()
        assertEquals(listOf("select b"), calls)
    }

    @Test
    fun aCandidateWithAPictureUrl_doesNotBreakTheList() {
        show(results(listOf(card("a").copy(imageUrl = "https://img.example/a.png"))))

        tag(ScanTags.candidate("a")).assertIsDisplayed()
    }

    @Test
    fun moreCandidates_areOneTapAway() {
        show(results(listOf(card("a")), hasMore = true))

        tag(ScanTags.MORE).performScrollTo().performClick()
        composeRule.onNodeWithText("Plus…").performScrollTo().assertIsDisplayed()
        assertEquals(listOf("more"), calls)
    }

    @Test
    fun whileLoadingMore_theButtonIsDisabled() {
        show(results(listOf(card("a")), hasMore = true).copy(isLoadingMore = true))

        tag(ScanTags.MORE).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun noMatch_saysNothingWasAdded_andOffersToScanAgainOrSearch() {
        show(results())

        tag(ScanTags.NO_MATCH).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "rien n'a été ajouté",
            substring = true
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Seules les cartes en anglais",
            substring = true
        ).performScrollTo().assertIsDisplayed()
        tag(ScanTags.SCAN_AGAIN).performScrollTo().performClick()
        tag(ScanTags.MANUAL).performScrollTo().performClick()
        assertEquals(listOf("again", "manual"), calls)
    }

    @Test
    fun aMatchFailure_isAnErrorWithRetry_notAnEmptyResult() {
        show(results(failure = RequestFailure.NETWORK))

        tag(ScanTags.FAILURE).performScrollTo().assertIsDisplayed()
        tag(ScanTags.NO_MATCH).assertDoesNotExist()
        tag(ScanTags.RETRY).performScrollTo().performClick()
        assertEquals(listOf("retry"), calls)
    }

    @Test
    fun aFailureWhileLoadingMore_retriesTheLoadMore() {
        show(results(listOf(card("a")), hasMore = true, failure = RequestFailure.SERVER))

        tag(ScanTags.FAILURE).performScrollTo().assertIsDisplayed()
        tag(ScanTags.RETRY).performScrollTo().performClick()
        assertEquals(listOf("more"), calls)
    }

    @Test
    fun aReadingWithNothingInIt_isNotShown() {
        show(results(reading = MatchQuery()))

        tag(ScanTags.READING).assertDoesNotExist()
    }

    @Test
    fun back_callsTheAction() {
        show(granted)

        tag(ScanTags.BACK).performScrollTo().performClick()
        assertEquals(listOf("back"), calls)
    }
}
