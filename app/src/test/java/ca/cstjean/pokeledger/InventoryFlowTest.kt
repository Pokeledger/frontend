package ca.cstjean.pokeledger

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios
import ca.cstjean.pokeledger.ui.AppTags
import ca.cstjean.pokeledger.ui.card.CardDetailTags
import ca.cstjean.pokeledger.ui.inventory.InventoryTags
import ca.cstjean.pokeledger.ui.inventory.SetInventoryTags
import ca.cstjean.pokeledger.ui.login.LoginTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * « Par extension » through the real activity, with the simulated services: one row per extension, three cards in
 * view and the others a slide away, and the name of an extension opening all its cards.
 */
@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en-w411dp-h4000dp")
class InventoryFlowTest {
    @get:Rule
    val activityRule = createAndroidComposeRule<MainActivity>()

    private fun waitForTag(tag: String) = activityRule.waitUntil(WAIT_MILLIS) {
        activityRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForNoTag(tag: String) = activityRule.waitUntil(WAIT_MILLIS) {
        activityRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
    }

    private fun count(tag: String) = activityRule.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun signInAsAsh() {
        waitForTag(LoginTags.IDENTIFIER)
        activityRule.onNodeWithTag(
            LoginTags.IDENTIFIER
        ).performTextInput(MockAuthScenarios.USER_EMAIL)
        activityRule.onNodeWithTag(
            LoginTags.PASSWORD
        ).performTextInput(MockAuthScenarios.USER_PASSWORD)
        activityRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()
        waitForTag(AppTags.BOTTOM_BAR)
    }

    @Test
    fun theInventory_isOneRowPerExtension_withThreeCardsInView() {
        signInAsAsh()

        // Ash owns cards of three extensions: three rows, without reading the cards one by one first.
        waitForTag(InventoryTags.shelf(SET_151))
        waitForTag(InventoryTags.shelf(SET_PRISMATIC))
        waitForTag(InventoryTags.shelf(SET_SCARLET_VIOLET))
        // The 151 row has six cards: three are in view, the sixth is a slide away.
        activityRule.onNodeWithTag(InventoryTags.card(EEVEE)).assertIsDisplayed()
        assertEquals(0, count(InventoryTags.card(FLAREON)))
        activityRule.onNodeWithTag(InventoryTags.shelf(SET_151))
            .performScrollToNode(hasTestTag(InventoryTags.card(FLAREON)))
        waitForTag(InventoryTags.card(FLAREON))
        activityRule.onNodeWithTag(InventoryTags.shelf(SET_151))
            .performScrollToNode(hasTestTag(InventoryTags.card(BULBASAUR)))
        waitForTag(InventoryTags.card(BULBASAUR))
    }

    @Test
    fun pressingTheNameOfAnExtension_showsAllItsCards_andBackComesBackToTheRows() {
        signInAsAsh()
        waitForTag(InventoryTags.header(SET_151))

        activityRule.onNodeWithTag(InventoryTags.header(SET_151)).performClick()

        waitForTag(SetInventoryTags.GRID)
        activityRule.onNodeWithText("151").assertIsDisplayed()
        // Every card of the extension, no slide needed.
        listOf(BULBASAUR, "sv3pt5-25", EEVEE, "sv3pt5-134", "sv3pt5-135", FLAREON).forEach {
            activityRule.onNodeWithTag(InventoryTags.card(it)).assertIsDisplayed()
        }
        // Another extension's cards are not there.
        assertEquals(0, count(InventoryTags.card("sv8pt5-11")))

        // A card opens its detail; back returns to the extension, then to the rows.
        activityRule.onNodeWithTag(InventoryTags.card(EEVEE)).performClick()
        waitForTag(CardDetailTags.NAME)
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(SetInventoryTags.GRID)
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(InventoryTags.SHELVES)
        waitForNoTag(SetInventoryTags.GRID)
        waitForTag(InventoryTags.shelf(SET_151))
    }

    @Test
    fun theBackButtonOfAnExtension_returnsToTheRows() {
        signInAsAsh()
        waitForTag(InventoryTags.header(SET_PRISMATIC))
        activityRule.onNodeWithTag(InventoryTags.header(SET_PRISMATIC)).performClick()
        waitForTag(SetInventoryTags.GRID)

        activityRule.onNodeWithTag(SetInventoryTags.BACK).performClick()

        waitForTag(InventoryTags.SHELVES)
    }

    private companion object {
        const val WAIT_MILLIS = 15_000L
        const val SET_151 = "sv3pt5"
        const val SET_PRISMATIC = "sv8pt5"
        const val SET_SCARLET_VIOLET = "sv1"
        const val BULBASAUR = "sv3pt5-1"
        const val EEVEE = "sv3pt5-133"
        const val FLAREON = "sv3pt5-136"
    }
}
