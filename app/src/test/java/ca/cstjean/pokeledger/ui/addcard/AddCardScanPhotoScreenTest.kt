package ca.cstjean.pokeledger.ui.addcard

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The photo of the scan in the details step (P2A26E1-147): a choice, then a clear failure if it is not saved. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class AddCardScanPhotoScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val eevee = card()
    private val calls = mutableListOf<String>()
    private val actions = AddCardActions(
        onUseScanPhotoChange = { calls += "use $it" },
        onRetryPhoto = { calls += "retry" },
        onSkipPhoto = { calls += "skip" }
    )
    private val details =
        AddCardUiState(step = AddStep.DETAILS, selected = eevee, finish = Finish.NORMAL)

    private fun show(state: AddCardUiState) {
        composeRule.setContent {
            PokeLedgerTheme { AddCardScreen(state = state, actions = actions) }
        }
    }

    @Test
    fun withoutAScanPhoto_nothingIsOffered() {
        show(details)

        composeRule.onAllNodesWithTag(AddCardTags.SCAN_PHOTO).assertCountEquals(0)
    }

    @Test
    fun thePhotoOfTheScan_isOffered_uncheckedAtFirst() {
        show(details.copy(scanPhoto = PhotoUpload(byteArrayOf(1), "image/jpeg")))

        composeRule.onNodeWithText("Utiliser la photo du scan pour cette carte")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(
            AddCardTags.SCAN_PHOTO
        ).performScrollTo().assertIsOff().performClick()
        assertEquals(listOf("use true"), calls)
    }

    @Test
    fun aPhotoNotSaved_saysWhy_andOffersToRetryOrToGoOn() {
        show(
            details.copy(
                scanPhoto = PhotoUpload(byteArrayOf(1), "image/jpeg"),
                useScanPhoto = true,
                photoPendingFor = Possession("p1", eevee, Finish.NORMAL, 1),
                photoError = PhotoError.Request(RequestFailure.NETWORK)
            )
        )

        composeRule.onNodeWithText(
            "La carte est ajoutée, mais la photo n'est pas enregistrée",
            substring = true
        )
            .performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag(AddCardTags.CONFIRM).assertCountEquals(0)
        composeRule.onNodeWithTag(AddCardTags.PHOTO_RETRY).performScrollTo().performClick()
        composeRule.onNodeWithTag(AddCardTags.PHOTO_SKIP).performScrollTo().performClick()
        assertEquals(listOf("retry", "skip"), calls)
    }
}
