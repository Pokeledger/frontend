package ca.cstjean.pokeledger

import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios
import ca.cstjean.pokeledger.ui.AppTags
import ca.cstjean.pokeledger.ui.addcard.AddCardTags
import ca.cstjean.pokeledger.ui.home.HomeTags
import ca.cstjean.pokeledger.ui.inventory.InventoryTags
import ca.cstjean.pokeledger.ui.login.ForgotPasswordTags
import ca.cstjean.pokeledger.ui.login.LoginRoute
import ca.cstjean.pokeledger.ui.login.LoginTags
import ca.cstjean.pokeledger.ui.register.RegisterRoute
import ca.cstjean.pokeledger.ui.register.RegisterTags
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// Runs on the JVM with Robolectric so the CI can test Compose UI without an emulator. The app is
// wired by Hilt as in production, with the simulated Auth service.
@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en")
class MainActivityTest {
    @get:Rule
    val activityRule = createAndroidComposeRule<MainActivity>()

    private fun waitForTag(tag: String) = activityRule.waitUntil(WAIT_MILLIS) {
        activityRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForText(text: String) = activityRule.waitUntil(WAIT_MILLIS) {
        activityRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun signIn(identifier: String, password: String) {
        waitForTag(LoginTags.IDENTIFIER)
        activityRule.onNodeWithTag(LoginTags.IDENTIFIER).performTextInput(identifier)
        activityRule.onNodeWithTag(LoginTags.PASSWORD).performTextInput(password)
        activityRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()
    }

    @Test
    fun launch_withoutSession_showsSignIn() {
        waitForTag(LoginTags.IDENTIFIER)

        activityRule.onNodeWithText("PokeLedger").assertIsDisplayed()
        activityRule.onNodeWithTag(LoginTags.SUBMIT).assertIsDisplayed()
        assertEquals(
            0,
            activityRule.onAllNodesWithTag(AppTags.RESTORING).fetchSemanticsNodes().size
        )
    }

    @Test
    fun emptySubmit_showsRequiredErrorsWithHilt() {
        waitForTag(LoginTags.SUBMIT)

        activityRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()

        activityRule.onAllNodesWithText("Ce champ est obligatoire.").fetchSemanticsNodes().let {
            check(it.size == 2) { "Expected 2 required errors, got ${it.size}" }
        }
    }

    @Test
    fun signInRoute_resolvesItsDefaultHiltViewModel() {
        activityRule.activity.runOnUiThread {
            activityRule.activity.setContent {
                PokeLedgerTheme {
                    LoginRoute(
                        sessionLost = false,
                        prefilledIdentifier = "ash@pokeledger.test",
                        onForgotPassword = {},
                        onCreateAccount = {}
                    )
                }
            }
        }
        waitForTag(LoginTags.IDENTIFIER)
        activityRule.onNodeWithTag(LoginTags.IDENTIFIER).assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.EditableText,
                AnnotatedString("ash@pokeledger.test")
            )
        )
    }

    @Test
    fun signUpRoute_resolvesItsDefaultHiltViewModel() {
        activityRule.activity.runOnUiThread {
            activityRule.activity.setContent {
                PokeLedgerTheme { RegisterRoute(onRegistered = {}) }
            }
        }
        waitForTag(RegisterTags.EMAIL)
        activityRule.onNodeWithTag(RegisterTags.SIGN_IN).performScrollTo().performClick()
        activityRule.onNodeWithTag(RegisterTags.EMAIL).performScrollTo().assertIsDisplayed()
    }

    private fun openTheInventory() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        waitForTag(HomeTags.INVENTORY)
        activityRule.onNodeWithTag(HomeTags.INVENTORY).performClick()
        waitForTag(InventoryTags.EMPTY)
    }

    @Test
    fun catalogue_isReachableAfterSignIn_andBackPreservesItsNavigation() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        waitForTag(HomeTags.CATALOGUE)
        activityRule.onNodeWithTag(HomeTags.CATALOGUE).performScrollTo().performClick()
        waitForText("151")
        activityRule.onNodeWithText("151").performClick()
        waitForText("Eevee")
        activityRule.onNodeWithText("Eevee").performClick()
        waitForTag("detail")

        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag("cards")
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag("extensions")
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(HomeTags.GREETING)

        activityRule.onNodeWithTag(HomeTags.INVENTORY).performScrollTo().performClick()
        waitForTag(InventoryTags.EMPTY)
    }

    @Test
    fun catalogue_survivesActivityRecreation() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        waitForTag(HomeTags.CATALOGUE)
        activityRule.onNodeWithTag(HomeTags.CATALOGUE).performScrollTo().performClick()
        waitForTag("extensions")

        activityRule.activityRule.scenario.recreate()

        waitForTag("extensions")
        waitForText("151")
        activityRule.onNodeWithText("151").assertIsDisplayed()
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(HomeTags.GREETING)
    }

    @Test
    fun catalogue_newVisitAndNewSession_doNotReusePreviousViewModels() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        openCatalogue()
        activityRule.onNodeWithContentDescription("Scénario mock: Mock : succès").performClick()
        activityRule.onNodeWithText("Mock : données absentes").performClick()
        waitForText("151")
        activityRule.onNodeWithContentDescription(
            "Nom anglais de la carte"
        ).performTextInput("eevee")
        waitForText("151 · Indisponible")
        activityRule.onNodeWithText("151 · Indisponible").performClick()
        waitForTag("detail")
        activityRule.activityRule.scenario.recreate()
        waitForTag("detail")
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag("search-results")
        activityRule.onNodeWithContentDescription(
            "Nom anglais de la carte"
        ).assertTextEquals("eevee")
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag("extensions")
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(HomeTags.GREETING)

        openCatalogue()
        assertFreshCatalogue()
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(HomeTags.GREETING)
        activityRule.onNodeWithTag(HomeTags.SIGN_OUT).performScrollTo().performClick()
        signIn(MockAuthScenarios.ADMIN_EMAIL, MockAuthScenarios.ADMIN_PASSWORD)
        openCatalogue()
        assertFreshCatalogue()
    }

    private fun openCatalogue() {
        waitForTag(HomeTags.CATALOGUE)
        activityRule.onNodeWithTag(HomeTags.CATALOGUE).performScrollTo().performClick()
        waitForText("151")
    }

    private fun assertFreshCatalogue() {
        activityRule.onNodeWithTag("extensions").assertIsDisplayed()
        activityRule.onNodeWithContentDescription("Nom anglais de la carte")
            .assert(
                SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(""))
            )
        activityRule.onNodeWithContentDescription(
            "Scénario mock: Mock : succès"
        ).assertIsDisplayed()
    }

    @Test
    fun addingACard_endsOnTheUpdatedInventory() {
        openTheInventory()

        activityRule.onNodeWithTag(InventoryTags.ADD).performClick()
        waitForTag(AddCardTags.card("mock-card-eevee"))
        activityRule.onNodeWithTag(AddCardTags.card("mock-card-eevee")).performScrollTo()
            .performClick()
        activityRule.onNodeWithTag(AddCardTags.CONFIRM).performScrollTo().performClick()
        activityRule.waitUntil(WAIT_MILLIS) {
            activityRule.onAllNodesWithText("Quantité : 1").fetchSemanticsNodes().isNotEmpty()
        }

        activityRule.onNodeWithText("Eevee").assertIsDisplayed()
        assertEquals(
            0,
            activityRule.onAllNodesWithTag(InventoryTags.EMPTY).fetchSemanticsNodes().size
        )
    }

    @Test
    fun leavingTheAddFlow_returnsToTheInventory() {
        openTheInventory()
        activityRule.onNodeWithTag(InventoryTags.ADD).performClick()
        waitForTag(AddCardTags.BACK)

        activityRule.onNodeWithTag(AddCardTags.BACK).performClick()

        waitForTag(InventoryTags.ADD)
    }

    @Test
    fun inventory_backGoesToTheHome() {
        openTheInventory()

        activityRule.activity.onBackPressedDispatcher.onBackPressed()

        waitForTag(HomeTags.GREETING)
    }

    @Test
    fun wrongPassword_staysOnSignInWithAMessage() {
        signIn(MockAuthScenarios.USER_EMAIL, "wrong-password")

        waitForTag(LoginTags.FAILURE)

        activityRule.onNodeWithText("Courriel, nom d'utilisateur ou mot de passe incorrect.")
            .assertIsDisplayed()
        assertEquals(
            0,
            activityRule.onAllNodesWithTag(HomeTags.GREETING).fetchSemanticsNodes().size
        )
    }

    @Test
    fun signIn_opensThePrivateHome_andSignOutBringsTheSignInBack() {
        signIn(MockAuthScenarios.USER_USERNAME, MockAuthScenarios.USER_PASSWORD)

        waitForTag(HomeTags.GREETING)
        activityRule.onNodeWithText("Bonjour, Ash_Ketchum!").assertIsDisplayed()

        activityRule.onNodeWithTag(HomeTags.SIGN_OUT).performClick()

        waitForTag(LoginTags.IDENTIFIER)
        assertEquals(
            0,
            activityRule.onAllNodesWithTag(HomeTags.GREETING).fetchSemanticsNodes().size
        )
        // A fresh form: the previous user's input is not left behind.
        assertEquals(
            0,
            activityRule.onAllNodesWithText(
                MockAuthScenarios.USER_USERNAME
            ).fetchSemanticsNodes().size
        )
    }

    @Test
    fun admin_seesTheAdminMark() {
        signIn(MockAuthScenarios.ADMIN_EMAIL, MockAuthScenarios.ADMIN_PASSWORD)

        waitForTag(HomeTags.ADMIN)

        activityRule.onNodeWithTag(HomeTags.ADMIN).assertIsDisplayed()
    }

    @Test
    fun signedIn_backLeavesTheApp_insteadOfGoingToSignIn() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        waitForTag(HomeTags.GREETING)

        activityRule.activity.onBackPressedDispatcher.onBackPressed()

        activityRule.waitUntil(WAIT_MILLIS) { activityRule.activity.isFinishing }
    }

    @Test
    fun afterSignOut_backLeavesTheApp_neverTheHome() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        waitForTag(HomeTags.SIGN_OUT)
        activityRule.onNodeWithTag(HomeTags.SIGN_OUT).performClick()
        waitForTag(LoginTags.IDENTIFIER)

        activityRule.activity.onBackPressedDispatcher.onBackPressed()

        activityRule.waitUntil(WAIT_MILLIS) { activityRule.activity.isFinishing }
    }

    @Test
    fun theHomeSurvivesARecreationOfTheActivity() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        waitForTag(HomeTags.GREETING)

        activityRule.activityRule.scenario.recreate()

        waitForTag(HomeTags.GREETING)
    }

    @Test
    fun signUpThenContinue_prefillsTheSignInWithTheNewEmail() {
        waitForTag(LoginTags.CREATE_ACCOUNT)
        activityRule.onNodeWithTag(LoginTags.CREATE_ACCOUNT).performScrollTo().performClick()
        waitForTag(RegisterTags.EMAIL)
        activityRule.onNodeWithTag(RegisterTags.EMAIL).performTextInput("misty@pokeledger.test")
        activityRule.onNodeWithTag(RegisterTags.USERNAME).performTextInput("Misty")
        activityRule.onNodeWithTag(RegisterTags.PASSWORD).performTextInput("Staryu1234")
        activityRule.onNodeWithTag(
            RegisterTags.PASSWORD_CONFIRMATION
        ).performTextInput("Staryu1234")
        activityRule.onNodeWithTag(RegisterTags.SUBMIT).performScrollTo().performClick()
        waitForTag(RegisterTags.CONTINUE)

        activityRule.onNodeWithTag(RegisterTags.CONTINUE).performScrollTo().performClick()

        waitForTag(LoginTags.IDENTIFIER)
        activityRule.onNodeWithText("misty@pokeledger.test").assertIsDisplayed()
    }

    @Test
    fun registerScreen_hasALinkBackToSignIn_andSystemBackDoesToo() {
        waitForTag(LoginTags.CREATE_ACCOUNT)
        activityRule.onNodeWithTag(LoginTags.CREATE_ACCOUNT).performScrollTo().performClick()
        waitForTag(RegisterTags.SIGN_IN)
        activityRule.onNodeWithTag(RegisterTags.SIGN_IN).performScrollTo().performClick()
        waitForTag(LoginTags.IDENTIFIER)

        activityRule.onNodeWithTag(LoginTags.CREATE_ACCOUNT).performScrollTo().performClick()
        waitForTag(RegisterTags.EMAIL)
        activityRule.activity.onBackPressedDispatcher.onBackPressed()

        waitForTag(LoginTags.IDENTIFIER)
    }

    @Test
    fun forgotPassword_opensTheRecoveryScreen_andComesBack() {
        waitForTag(LoginTags.FORGOT_PASSWORD)
        activityRule.onNodeWithTag(LoginTags.FORGOT_PASSWORD).performScrollTo().performClick()

        waitForTag(ForgotPasswordTags.BACK)
        activityRule.onNodeWithTag(ForgotPasswordTags.BACK).performClick()

        waitForTag(LoginTags.IDENTIFIER)
    }

    private companion object {
        const val WAIT_MILLIS = 10_000L
    }
}
