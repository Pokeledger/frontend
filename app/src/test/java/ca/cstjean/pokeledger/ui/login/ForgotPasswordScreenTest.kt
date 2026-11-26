package ca.cstjean.pokeledger.ui.login

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.RecoveryResult
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class ForgotPasswordScreenTest {
    @get:Rule
    val compose = createComposeRule()
    private val repository = FakeRecoveryRepository()
    private val model = ForgotPasswordViewModel(repository, SavedStateHandle())
    private var recovered = ""
    private var back = 0

    private fun show() {
        compose.setContent {
            PokeLedgerTheme {
                ForgotPasswordRoute(
                    onBack = { back++ },
                    onRecovered = { recovered = it },
                    viewModel = model
                )
            }
        }
    }

    private fun click(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
    }

    private fun enter(tag: String, value: String) {
        compose.onNodeWithTag(tag).performScrollTo().performTextInput(value)
    }

    private fun request() {
        enter(ForgotPasswordTags.EMAIL, "ash@pokeledger.test")
        click(ForgotPasswordTags.SUBMIT)
        compose.runOnIdle { repository.requested.complete(RecoveryResult.Success) }
        compose.onNodeWithTag(ForgotPasswordTags.CODE).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun neutralConfirmationThenResetAndExplicitReturnToLogin() {
        show()
        request()
        compose.onNodeWithText(
            "Si un compte correspond à ce courriel, un code lui a été envoyé. " +
                "Vérifiez aussi les courriels indésirables, puis entrez le code et votre nouveau mot de passe."
        ).performScrollTo().assertIsDisplayed()
        enter(ForgotPasswordTags.CODE, "123456")
        enter(ForgotPasswordTags.PASSWORD, "NewPassword25")
        enter(ForgotPasswordTags.CONFIRMATION, "NewPassword25")
        click(ForgotPasswordTags.SUBMIT)
        compose.onNodeWithTag(ForgotPasswordTags.SUBMIT).assertIsNotEnabled()
        compose.onNodeWithTag(ForgotPasswordTags.RESEND).assertIsNotEnabled()
        compose.onNodeWithTag(ForgotPasswordTags.SUCCESS).assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, repository.resets.size)
            repository.reset.complete(RecoveryResult.Success)
        }
        compose.onNodeWithTag(ForgotPasswordTags.SUCCESS).performScrollTo().assertIsDisplayed()
        click(ForgotPasswordTags.CONTINUE)
        assertEquals("ash@pokeledger.test", recovered)
        assertEquals("", model.state.value.password)
    }

    @Test
    fun errorsAllowCorrectionAndRetry_withoutLosingThePassword() {
        show()
        click(ForgotPasswordTags.SUBMIT)
        compose.onNodeWithText("Ce champ est obligatoire.").assertIsDisplayed()
        request()
        enter(ForgotPasswordTags.CODE, "123")
        enter(ForgotPasswordTags.PASSWORD, "NewPassword25")
        enter(ForgotPasswordTags.CONFIRMATION, "NewPassword25")
        click(ForgotPasswordTags.SUBMIT)
        compose.onNodeWithText("Entrez les six chiffres du code reçu.")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(ForgotPasswordTags.CODE).performTextReplacement("123456")
        click(ForgotPasswordTags.SUBMIT)
        compose.runOnIdle { repository.reset.complete(RecoveryResult.InvalidCode) }
        compose.onNodeWithTag(ForgotPasswordTags.FAILURE).performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            assertEquals("NewPassword25", model.state.value.password)
            repository.reset = CompletableDeferred()
        }
        click(ForgotPasswordTags.SUBMIT)
        compose.runOnIdle { repository.reset.complete(RecoveryResult.Success) }
        compose.onNodeWithTag(ForgotPasswordTags.SUCCESS).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun leavingDuringRequestCancelsTheVisit_andClearsSavedInput() {
        show()
        enter(ForgotPasswordTags.EMAIL, "ash@pokeledger.test")
        click(ForgotPasswordTags.SUBMIT)
        click(ForgotPasswordTags.BACK)
        compose.runOnIdle { repository.requested.complete(RecoveryResult.Success) }
        compose.runOnIdle {
            assertEquals(1, back)
            assertEquals(ForgotPasswordUiState(), model.state.value)
            assertTrue(recovered.isEmpty())
        }
    }

    @Test
    fun serverRefusalsAndTransportFailuresKeepTheForm_andAllowResending() {
        show()
        request()
        enter(ForgotPasswordTags.CODE, "123456")
        enter(ForgotPasswordTags.PASSWORD, "NewPassword25")
        enter(ForgotPasswordTags.CONFIRMATION, "NewPassword25")
        val errors = mapOf(
            RecoveryResult.ExpiredCode to R.string.forgot_expired_code,
            RecoveryResult.Rejected to R.string.forgot_refused,
            RecoveryResult.TooManyRequests to R.string.login_error_too_many_requests,
            RecoveryResult.NetworkError to R.string.login_error_network,
            RecoveryResult.ServerError to R.string.login_error_server
        )
        val context = ApplicationProvider.getApplicationContext<Context>()
        errors.forEach { (result, message) ->
            compose.runOnIdle { repository.reset = CompletableDeferred() }
            click(ForgotPasswordTags.SUBMIT)
            compose.runOnIdle { repository.reset.complete(result) }
            compose.onNodeWithText(context.getString(message)).performScrollTo().assertIsDisplayed()
            compose.runOnIdle { assertEquals("NewPassword25", model.state.value.password) }
        }
        compose.runOnIdle { repository.requested = CompletableDeferred() }
        click(ForgotPasswordTags.RESEND)
        compose.runOnIdle { repository.requested.complete(RecoveryResult.Success) }
        compose.runOnIdle { assertEquals("", model.state.value.code) }
        compose.onNodeWithText(context.getString(R.string.forgot_change_email))
            .performScrollTo().performClick()
        compose.onNodeWithTag(ForgotPasswordTags.EMAIL).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals("", model.state.value.password) }
    }

    @Test
    fun passwordErrorsAreReadable_andVisibilityAndKeyboardSubmissionWork() {
        show()
        request()
        enter(ForgotPasswordTags.PASSWORD, "short")
        enter(ForgotPasswordTags.CONFIRMATION, "different")
        click(ForgotPasswordTags.SUBMIT)
        val context = ApplicationProvider.getApplicationContext<Context>()
        compose.onNodeWithText(
            context.getString(R.string.register_error_password_too_short, 8, 128)
        ).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.register_error_password_mismatch))
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.login_show_password))
            .performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.login_hide_password))
            .performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag(ForgotPasswordTags.PASSWORD)
            .performScrollTo().performTextReplacement("NewPassword25")
        compose.onNodeWithTag(ForgotPasswordTags.CONFIRMATION)
            .performScrollTo().performTextReplacement("NewPassword25")
        enter(ForgotPasswordTags.CODE, "123456")
        // The code comes first; the keyboard sends the form from the last field, the confirmation.
        compose.onNodeWithTag(ForgotPasswordTags.CONFIRMATION).performImeAction()
        compose.runOnIdle {
            assertEquals(1, repository.resets.size)
            repository.reset.complete(RecoveryResult.Success)
        }
        compose.onNodeWithTag(ForgotPasswordTags.SUCCESS).performScrollTo().assertIsDisplayed()
    }
}
