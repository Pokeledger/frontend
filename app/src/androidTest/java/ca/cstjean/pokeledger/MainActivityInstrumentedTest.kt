package ca.cstjean.pokeledger

import android.view.View
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios
import ca.cstjean.pokeledger.ui.AppTags
import ca.cstjean.pokeledger.ui.MainTab
import ca.cstjean.pokeledger.ui.login.LoginTags
import ca.cstjean.pokeledger.ui.more.MoreTags
import ca.cstjean.pokeledger.ui.register.RegisterTags
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Runs on a device or emulator: ./gradlew connectedDebugAndroidTest
// Sign-up and sign-in journeys against the simulated Auth service (pokeledger.mock.auth=true), in the
// device language, with the real Android Keystore.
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
        // A session saved by a previous test (or a previous run) opens on the private screens.
        waitForTag(LoginTags.IDENTIFIER, AppTags.BOTTOM_BAR)
        if (count(AppTags.BOTTOM_BAR) > 0) signOut()
    }

    private fun signOut() {
        activityRule.onNodeWithTag(MainTab.MORE.tag).performClick()
        waitForTag(MoreTags.SIGN_OUT)
        activityRule.onNodeWithTag(MoreTags.SIGN_OUT).performClick()
        waitForTag(LoginTags.IDENTIFIER)
    }

    // The simulated server keeps its accounts on the device: each run signs up a new one.
    private val unique = System.currentTimeMillis().toString().takeLast(UNIQUE_DIGITS)

    private fun count(tag: String) = activityRule.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun waitForTag(vararg tags: String) {
        activityRule.waitUntil(timeoutMillis = 5_000) { tags.any { count(it) > 0 } }
    }

    private fun waitForText(text: String) {
        activityRule.waitUntilAtLeastOneExists(hasText(text), timeoutMillis = 5_000)
    }

    private fun openSignUp() {
        activityRule.onNodeWithTag(LoginTags.CREATE_ACCOUNT).performScrollTo().performClick()
        waitForTag(RegisterTags.EMAIL)
    }

    private fun fillForm(email: String, username: String) {
        activityRule.onNodeWithTag(RegisterTags.EMAIL).performTextInput(email)
        activityRule.onNodeWithTag(RegisterTags.USERNAME).performTextInput(username)
        activityRule.onNodeWithTag(RegisterTags.PASSWORD).performTextInput("Pikachu25")
        activityRule.onNodeWithTag(RegisterTags.PASSWORD_CONFIRMATION).performTextInput("Pikachu25")
        // The keyboard is open: bring the button back into the scrolled area before tapping it.
        activityRule.onNodeWithTag(RegisterTags.SUBMIT).performScrollTo().performClick()
    }

    private fun signIn(identifier: String, password: String) {
        activityRule.onNodeWithTag(LoginTags.IDENTIFIER).performTextInput(identifier)
        activityRule.onNodeWithTag(LoginTags.PASSWORD).performTextInput(password)
        activityRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()
    }

    @Test
    fun validSignUp_signsTheNewAccountIn() {
        openSignUp()
        fillForm("ash$unique@example.com", "ash_$unique")

        waitForTag(AppTags.BOTTOM_BAR)
        assertEquals(0, count(LoginTags.IDENTIFIER))
    }

    @Test
    fun takenUsername_isShownUnderTheField() {
        openSignUp()
        fillForm("misty$unique@example.com", MockAuthScenarios.TAKEN_USERNAME)

        waitForText(context.getString(R.string.register_error_username_taken))
    }

    @Test
    fun networkError_isShown() {
        openSignUp()
        fillForm(MockAuthScenarios.NETWORK_ERROR_EMAIL, "brock")

        waitForText(context.getString(R.string.register_error_network))
    }

    @Test
    fun wrongPassword_isRefusedWithAMessage() {
        signIn(MockAuthScenarios.USER_EMAIL, "wrong-password")

        waitForText(context.getString(R.string.login_error_invalid_credentials))
        assertEquals(0, count(AppTags.BOTTOM_BAR))
    }

    @Test
    fun validSignIn_opensTheCollection_theSessionSurvivesARecreation_andSignOutClosesIt() {
        signIn(MockAuthScenarios.USER_USERNAME, MockAuthScenarios.USER_PASSWORD)
        waitForTag(AppTags.BOTTOM_BAR)

        // The session is read again from the encrypted store when the activity is recreated.
        activityRule.activityRule.scenario.recreate()
        waitForTag(AppTags.BOTTOM_BAR)

        signOut()
        activityRule.onNode(hasTestTag(LoginTags.SUBMIT)).assertIsDisplayed()
    }

    private companion object {
        const val UNIQUE_DIGITS = 8
    }
}
