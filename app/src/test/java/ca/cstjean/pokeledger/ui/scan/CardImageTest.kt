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
@Config(qualifiers = "en")
class CardImageTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aCardWithoutPicture_showsTheStandIn() {
        composeRule.setContent { PokeLedgerTheme { CardImage(null, "Eevee") } }

        composeRule.onNodeWithTag(CardImageTags.PLACEHOLDER).assertIsDisplayed()
    }

    @Test
    fun aPictureThatCannotBeLoaded_fallsBackToTheStandIn() {
        // No server answers at this address: loading fails (or is pending), and the stand-in shows.
        composeRule.setContent {
            PokeLedgerTheme { CardImage("https://pictures.invalid/eevee.png", "Eevee") }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(CardImageTags.PLACEHOLDER).assertIsDisplayed()
    }
}
