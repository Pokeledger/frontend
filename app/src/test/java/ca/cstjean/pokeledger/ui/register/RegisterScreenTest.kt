package ca.cstjean.pokeledger.ui.register

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.auth.Account
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "fr")
class RegisterScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        state: RegisterUiState,
        actions: RegisterActions = RegisterActions(),
        dark: Boolean = false
    ) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) { RegisterScreen(state = state, actions = actions) }
        }
    }

    private fun hasError(message: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.Error, message)

    @Test
    fun emptyForm_showsRequiredFieldsAndRules() {
        show(RegisterUiState())

        composeRule.onNodeWithText("Créer un compte").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Tous les champs sont obligatoires.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText(
            "3 à 20 caractères : lettres, chiffres ou _"
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Au moins 8 caractères, sans émoji"
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(RegisterTags.SUBMIT).assertIsEnabled()
    }

    @Test
    fun fieldErrors_areShownUnderTheirFieldAndAnnounced() {
        show(
            RegisterUiState(
                fieldErrors = mapOf(
                    RegistrationField.EMAIL to FieldError.ALREADY_USED,
                    RegistrationField.USERNAME to FieldError.TOO_SHORT,
                    RegistrationField.PASSWORD to FieldError.INVALID_CHARACTERS,
                    RegistrationField.PASSWORD_CONFIRMATION to FieldError.MISMATCH
                )
            )
        )

        val email = "Ce courriel est déjà utilisé par un autre compte."
        composeRule.onNodeWithText(email).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(RegisterTags.EMAIL).assert(hasError(email))
        composeRule.onNodeWithText(
            "Le nom d'utilisateur doit contenir au moins 3 caractères."
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Le mot de passe ne peut pas contenir d'émojis, de pictogrammes ni de caractères " +
                "invisibles."
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Les mots de passe ne correspondent pas."
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun typing_andSubmittingFromTheKeyboard_callTheActions() {
        var submits = 0
        var state by mutableStateOf(RegisterUiState())
        val actions = RegisterActions(
            onEmailChange = { state = state.copy(email = it) },
            onUsernameChange = { state = state.copy(username = it) },
            onPasswordChange = { state = state.copy(password = it) },
            onPasswordConfirmationChange = { state = state.copy(passwordConfirmation = it) },
            onSubmit = { submits++ }
        )
        composeRule.setContent {
            PokeLedgerTheme { RegisterScreen(state = state, actions = actions) }
        }

        composeRule.onNodeWithTag(RegisterTags.EMAIL).performTextInput("ash@example.com")
        composeRule.onNodeWithTag(RegisterTags.USERNAME).performTextInput("ash")
        composeRule.onNodeWithTag(RegisterTags.PASSWORD).performTextInput("Pikachu25")
        composeRule.onNodeWithTag(RegisterTags.PASSWORD_CONFIRMATION).performTextInput("Pikachu26")
        composeRule.onNodeWithTag(RegisterTags.PASSWORD_CONFIRMATION).performImeAction()
        composeRule.onNodeWithTag(RegisterTags.SUBMIT).performScrollTo().performClick()

        assertEquals(RegisterUiState("ash@example.com", "ash", "Pikachu25", "Pikachu26"), state)
        assertEquals(2, submits)
    }

    @Test
    fun passwordIsHiddenUntilShown() {
        var toggles = 0
        var state by mutableStateOf(RegisterUiState(password = "Pikachu25"))
        val actions = RegisterActions(onTogglePasswordVisibility = {
            toggles++
            state = state.copy(passwordVisible = !state.passwordVisible)
        })
        composeRule.setContent {
            PokeLedgerTheme { RegisterScreen(state = state, actions = actions) }
        }

        assertNotEquals("Pikachu25", shownPassword())
        composeRule.onNodeWithText("Afficher").performScrollTo().performClick()
        assertEquals("Pikachu25", shownPassword())
        composeRule.onNodeWithText("Masquer").performScrollTo().assertIsDisplayed()
        assertEquals(1, toggles)
    }

    /** Text drawn in the password field, after the visual transformation. */
    private fun shownPassword(): String = composeRule.onNodeWithTag(RegisterTags.PASSWORD)
        .fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    @Test
    fun submitting_disablesTheFormAndShowsProgress() {
        show(RegisterUiState(email = "ash@example.com", isSubmitting = true), dark = true)

        composeRule.onNodeWithText("Création du compte…").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(RegisterTags.SUBMIT).assertIsNotEnabled()
        composeRule.onNodeWithTag(RegisterTags.EMAIL).assertIsNotEnabled()
    }

    @Test
    fun networkFailure_isShownAndValuesAreKept() {
        show(
            RegisterUiState(
                email = "ash@example.com",
                username = "ash_ketchum",
                failure = RegisterFailure.NETWORK
            )
        )

        composeRule.onNodeWithTag(RegisterTags.FAILURE).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Impossible de joindre le serveur. Vérifiez votre connexion et réessayez."
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("ash@example.com").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("ash_ketchum").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun tooManyRequests_isShown() {
        show(RegisterUiState(failure = RegisterFailure.TOO_MANY_REQUESTS))

        composeRule.onNodeWithText("Trop de tentatives. Réessayez plus tard.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun serverFailure_isShown() {
        show(RegisterUiState(failure = RegisterFailure.SERVER))

        composeRule.onNodeWithText(
            "Une erreur est survenue sur le serveur. Réessayez plus tard."
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun success_confirmsTheCreationAndContinues() {
        val account = Account("6f1c", "ash@example.com", "ash_ketchum")
        val continued = mutableListOf<Account>()
        show(RegisterUiState(account = account), RegisterActions(onContinue = { continued += it }))

        composeRule.onNodeWithText("Compte créé").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Bienvenue, ash_ketchum! Votre compte associé à ash@example.com est prêt."
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(RegisterTags.SUBMIT).assertDoesNotExist()
        composeRule.onNodeWithTag(RegisterTags.CONTINUE).performScrollTo().performClick()
        assertEquals(listOf(account), continued)
    }

    @Test
    @Config(qualifiers = "fr")
    fun frenchDevice_showsFrenchTextsAndErrors() {
        show(
            RegisterUiState(
                fieldErrors = mapOf(
                    RegistrationField.USERNAME to FieldError.ALREADY_USED,
                    RegistrationField.PASSWORD to FieldError.TOO_LONG
                ),
                failure = RegisterFailure.NETWORK
            )
        )

        composeRule.onNodeWithText("Créer un compte").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Courriel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Nom d'utilisateur").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Ce nom d'utilisateur est déjà pris. Essayez-en un autre."
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Le mot de passe doit contenir au plus 128 caractères."
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Impossible de joindre le serveur. Vérifiez votre connexion et réessayez."
        )
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Créer le compte").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "de")
    fun unsupportedLanguage_fallsBackToFrench() {
        show(RegisterUiState())

        composeRule.onNodeWithText("Créer un compte").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Tous les champs sont obligatoires.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun everyFieldErrorPair_hasAMessage() {
        RegistrationField.entries.forEach { field ->
            FieldError.entries.forEach { error ->
                assertTrue(errorMessage(field, error) != 0)
            }
        }
    }
}
