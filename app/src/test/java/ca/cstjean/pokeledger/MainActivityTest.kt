package ca.cstjean.pokeledger

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.ui.register.RegisterTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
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
}
