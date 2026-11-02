package ca.cstjean.pokeledger

import android.view.View
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios
import ca.cstjean.pokeledger.ui.register.RegisterTags
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Runs on a device or emulator: ./gradlew connectedDebugAndroidTest
// Sign-up journeys against the simulated Auth service (pokeledger.mock.auth=true), in the device language.
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {
    @get:Rule
    val activityRule = createAndroidComposeRule<MainActivity>()

    private val context get() = activityRule.activity

    @Before
    fun setUp() {
        assumeTrue("Needs pokeledger.mock.auth=true", BuildConfig.MOCK_AUTH)
        // The password manager (e.g. Samsung Pass) offers to save the new account in a system window
        // that takes the focus away from the screen under test.
        activityRule.runOnUiThread {
            context.window.decorView.importantForAutofill =
                View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
    }

    private fun fillForm(email: String, username: String) {
        activityRule.onNodeWithTag(RegisterTags.EMAIL).performTextInput(email)
        activityRule.onNodeWithTag(RegisterTags.USERNAME).performTextInput(username)
        activityRule.onNodeWithTag(RegisterTags.PASSWORD).performTextInput("Pikachu25")
        activityRule.onNodeWithTag(RegisterTags.PASSWORD_CONFIRMATION).performTextInput("Pikachu25")
        // The keyboard is open: bring the button back into the scrolled area before tapping it.
        activityRule.onNodeWithTag(RegisterTags.SUBMIT).performScrollTo().performClick()
    }

    private fun waitForText(text: String) {
        activityRule.waitUntilAtLeastOneExists(hasText(text), timeoutMillis = 5_000)
    }

    @Test
    fun validSignUp_confirmsTheCreation() {
        fillForm("ash@example.com", "ash_ketchum")

        waitForText(context.getString(R.string.register_success_title))
        activityRule.onNodeWithTag(RegisterTags.CONTINUE).assertIsDisplayed()
    }

    @Test
    fun takenUsername_isShownUnderTheField() {
        fillForm("misty@example.com", MockAuthScenarios.TAKEN_USERNAME)

        waitForText(context.getString(R.string.register_error_username_taken))
    }

    @Test
    fun networkError_isShown() {
        fillForm(MockAuthScenarios.NETWORK_ERROR_EMAIL, "brock")

        waitForText(context.getString(R.string.register_error_network))
    }
}
