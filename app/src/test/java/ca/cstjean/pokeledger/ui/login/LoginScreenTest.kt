package ca.cstjean.pokeledger.ui.login

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.auth.FakeSessionStore
import ca.cstjean.pokeledger.domain.auth.LoginResult
import ca.cstjean.pokeledger.domain.auth.MutableClock
import ca.cstjean.pokeledger.domain.auth.SessionManager
import ca.cstjean.pokeledger.domain.auth.SessionState
import ca.cstjean.pokeledger.domain.auth.testSession
import ca.cstjean.pokeledger.ui.register.FakeAuthRepository
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Sign-in screen through its ViewModel: loading, validation and every error state. */
@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en")
class LoginScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val repository = FakeAuthRepository()
    private val sessions = SessionManager(FakeSessionStore(), repository, MutableClock())
    private val viewModel = LoginViewModel(repository, sessions, SavedStateHandle())
    private var forgot = 0
    private var create = 0

    private fun show(sessionLost: Boolean = false, prefilled: String = "") {
        composeRule.setContent {
            PokeLedgerTheme {
                LoginRoute(
                    sessionLost = sessionLost,
                    prefilledIdentifier = prefilled,
                    onForgotPassword = { forgot++ },
                    onCreateAccount = { create++ },
                    viewModel = viewModel
                )
            }
        }
    }

    private fun fillAndSubmit() {
        composeRule.onNodeWithTag(LoginTags.IDENTIFIER).performTextInput("ash@example.com")
        composeRule.onNodeWithTag(LoginTags.PASSWORD).performTextInput("Pikachu25")
        composeRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()
    }

    @Test
    fun emptySubmit_showsTheRequiredErrors() {
        show()

        composeRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()

        val required = composeRule.onAllNodesWithText("Ce champ est obligatoire.")
        assertEquals(2, required.fetchSemanticsNodes().size)
        assertTrue(repository.logins.isEmpty())
    }

    @Test
    fun noNoticeByDefault_andTheSessionLostMessageWhenAsked() {
        show()
        composeRule.onNodeWithTag(LoginTags.SESSION_LOST).assertDoesNotExist()
    }

    @Test
    fun sessionLost_explainsWhyTheUserIsBack() {
        show(sessionLost = true)

        composeRule.onNodeWithTag(LoginTags.SESSION_LOST).assertIsDisplayed()
        composeRule.onNodeWithText("Votre session a expiré", substring = true).assertIsDisplayed()
    }

    @Test
    fun prefilledIdentifier_isShown() {
        show(prefilled = "misty@example.com")

        composeRule.onNodeWithText("misty@example.com").assertIsDisplayed()
    }

    @Test
    fun submitting_showsLoadingAndDisablesTheForm_thenSignsIn() {
        show()

        fillAndSubmit()

        composeRule.onNodeWithText("Connexion…").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(LoginTags.SUBMIT).assertIsNotEnabled()
        composeRule.onNodeWithTag(LoginTags.FORGOT_PASSWORD).assertIsNotEnabled()
        assertEquals("ash@example.com", repository.logins.single().identifier)

        repository.answerLogin(LoginResult.Success(testSession()))
        composeRule.waitForIdle()

        assertTrue(sessions.state.value is SessionState.SignedIn)
    }

    @Test
    fun invalidCredentials_showsAMessageAndKeepsTheForm() {
        show()
        fillAndSubmit()

        repository.answerLogin(LoginResult.InvalidCredentials)

        composeRule.onNodeWithText("Courriel, nom d'utilisateur ou mot de passe incorrect.")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(LoginTags.SUBMIT).assertIsEnabled()
    }

    @Test
    fun eachFailure_hasItsOwnMessage() {
        val messages = mapOf(
            LoginResult.NetworkError to "Impossible de joindre le serveur",
            LoginResult.ServerError to "Une erreur est survenue sur le serveur",
            LoginResult.TooManyRequests to "Trop de tentatives"
        )
        show()
        fillAndSubmit()
        messages.entries.forEachIndexed { index, (result, text) ->
            if (index >
                0
            ) {
                composeRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()
            }
            repository.answerLogin(result)

            composeRule.onNodeWithText(text, substring = true).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun passwordToggle_switchesItsLabel() {
        show()

        composeRule.onNodeWithText("Afficher").performClick()

        composeRule.onNodeWithText("Masquer").assertIsDisplayed()
    }

    @Test
    fun links_leadToRecoveryAndSignUp() {
        show()

        composeRule.onNodeWithTag(LoginTags.FORGOT_PASSWORD).performScrollTo().performClick()
        composeRule.onNodeWithTag(LoginTags.CREATE_ACCOUNT).performScrollTo().performClick()

        assertEquals(1, forgot)
        assertEquals(1, create)
    }
}
