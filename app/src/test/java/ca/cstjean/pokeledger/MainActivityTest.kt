package ca.cstjean.pokeledger

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.ui.addcard.AddCardTags
import ca.cstjean.pokeledger.ui.inventory.InventoryTags
import ca.cstjean.pokeledger.ui.register.RegisterTags
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// Runs on the JVM with Robolectric so the CI can test Compose UI without an emulator.
@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en")
class MainActivityTest {
    @get:Rule
    val activityRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launch_showsSignUp() {
        activityRule.onNodeWithText("PokeLedger").assertIsDisplayed()
        activityRule.onNodeWithText("Créer un compte").assertIsDisplayed()
    }

    @Test
    fun emptySubmit_showsRequiredErrorsWithHilt() {
        activityRule.onNodeWithTag(RegisterTags.SUBMIT).performScrollTo().performClick()

        activityRule.onAllNodesWithText("Ce champ est obligatoire.").fetchSemanticsNodes().let {
            check(it.size == 4) { "Expected 4 required errors, got ${it.size}" }
        }
    }

    // The simulated services answer after a delay on the main looper: move its clock forward.
    private fun idle(seconds: Long = 3) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
        activityRule.waitForIdle()
    }

    private fun signUpAndOpenTheInventory() {
        activityRule.onNodeWithTag(RegisterTags.EMAIL).performTextInput("ash@example.com")
        activityRule.onNodeWithTag(RegisterTags.USERNAME).performTextInput("ash_ketchum")
        activityRule.onNodeWithTag(RegisterTags.PASSWORD).performTextInput("Pikachu25")
        activityRule.onNodeWithTag(RegisterTags.PASSWORD_CONFIRMATION).performTextInput("Pikachu25")
        activityRule.onNodeWithTag(RegisterTags.SUBMIT).performScrollTo().performClick()
        idle()
        activityRule.onNodeWithTag(RegisterTags.CONTINUE).performScrollTo().performClick()
        idle()
        idle()
    }

    @Test
    fun signUp_thenAddingACard_endsOnTheUpdatedInventory() {
        signUpAndOpenTheInventory()
        activityRule.onNodeWithTag(InventoryTags.EMPTY).assertIsDisplayed()

        activityRule.onNodeWithTag(InventoryTags.ADD).performClick()
        idle()
        idle()
        activityRule.onNodeWithTag(AddCardTags.card("mock-card-eevee")).performScrollTo()
            .performClick()
        activityRule.onNodeWithTag(AddCardTags.CONFIRM).performScrollTo().performClick()
        idle()
        idle()
        idle()

        activityRule.onNodeWithTag(InventoryTags.EMPTY).assertDoesNotExist()
        activityRule.onNodeWithText("Eevee").assertIsDisplayed()
        activityRule.onNodeWithText("Quantité : 1").assertIsDisplayed()
    }

    @Test
    fun leavingTheAddFlow_returnsToTheInventory() {
        signUpAndOpenTheInventory()
        activityRule.onNodeWithTag(InventoryTags.ADD).performClick()
        idle()
        idle()

        activityRule.onNodeWithTag(AddCardTags.BACK).performClick()
        idle()

        activityRule.onNodeWithTag(InventoryTags.ADD).assertIsDisplayed()
    }
}
