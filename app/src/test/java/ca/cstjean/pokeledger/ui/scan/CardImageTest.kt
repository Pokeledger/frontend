package ca.cstjean.pokeledger.ui.scan

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.CardImageTags
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class CardImageTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aCardWithoutPicture_showsTheStandIn() {
        composeRule.setContent { PokeLedgerTheme { CardImage(null, "Eevee") } }

        composeRule.onNodeWithTag(CardImageTags.PLACEHOLDER).assertIsDisplayed()
    }

    @Test
    fun aPictureNotLoaded_showsTheStandIn() {
        // No server answers at this address. Loading and failure both show the stand-in, and the test
        // cannot tell them apart (it does not wait for the network): it proves the picture is never
        // shown before it is loaded, not the error state itself.
        composeRule.setContent {
            PokeLedgerTheme { CardImage("https://pictures.invalid/eevee.png", "Eevee") }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(CardImageTags.PLACEHOLDER).assertIsDisplayed()
    }
}
