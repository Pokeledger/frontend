package ca.cstjean.pokeledger.ui.register

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.auth.Account
import ca.cstjean.pokeledger.domain.auth.FakeSessionStore
import ca.cstjean.pokeledger.domain.auth.LoginResult
import ca.cstjean.pokeledger.domain.auth.MutableClock
import ca.cstjean.pokeledger.domain.auth.RegisterResult
import ca.cstjean.pokeledger.domain.auth.SessionManager
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The route wires every screen action to the ViewModel. */
@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "fr")
class RegisterRouteTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val repository = FakeAuthRepository()
    private val sessions = SessionManager(FakeSessionStore(), repository, MutableClock())
    private val viewModel = RegisterViewModel(repository, sessions, SavedStateHandle())

    @Test
    fun fullSignUp_throughTheViewModel() {
        var registered: String? = null
        composeRule.setContent {
            PokeLedgerTheme {
                RegisterRoute(onRegistered = { registered = it }, viewModel = viewModel)
            }
        }

        composeRule.onNodeWithTag(RegisterTags.EMAIL).performTextInput("ash@example.com")
        composeRule.onNodeWithTag(RegisterTags.USERNAME).performTextInput("ash_ketchum")
        composeRule.onNodeWithTag(RegisterTags.PASSWORD).performTextInput("Pikachu25")
        composeRule.onNodeWithTag(RegisterTags.PASSWORD_CONFIRMATION).performTextInput("Pikachu25")
        composeRule.onNodeWithText("Afficher").performScrollTo().performClick()
        composeRule.onNodeWithTag(RegisterTags.SUBMIT).performScrollTo().performClick()

        composeRule.onNodeWithText("Création du compte…").performScrollTo().assertIsDisplayed()
        assertEquals("ash@example.com", repository.forms.single().email)
        assertNull(registered)

        repository.answer(RegisterResult.Success(Account("6f1c", "ash@example.com", "ash_ketchum")))
        // The automatic sign-in fails: the confirmation offers to continue to the sign-in form.
        composeRule.waitForIdle()
        repository.answerLogin(LoginResult.NetworkError)
        composeRule.onNodeWithText(
            "La connexion automatique n'a pas abouti : connectez-vous pour continuer."
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(RegisterTags.CONTINUE).performScrollTo().performClick()

        assertEquals("ash@example.com", registered)
    }

    @Test
    fun newViewModel_isBoundToTheScreen() {
        var current by mutableStateOf(viewModel)
        composeRule.setContent {
            PokeLedgerTheme { RegisterRoute(onRegistered = {}, viewModel = current) }
        }
        composeRule.onNodeWithTag(RegisterTags.USERNAME).performTextInput("ash")

        val other = RegisterViewModel(FakeAuthRepository(), sessions, SavedStateHandle())
        current = other
        composeRule.onNodeWithTag(RegisterTags.USERNAME).performTextInput("misty")

        assertEquals("ash", viewModel.state.value.username)
        assertEquals("misty", other.state.value.username)
    }
}
