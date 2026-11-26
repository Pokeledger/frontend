package ca.cstjean.pokeledger.ui.more

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The confirmation of « Supprimer mon compte »: the error of a refused password is shown under the field. */
@RunWith(AndroidJUnit4::class)
class DeleteAccountDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aWrongPasswordIsShownUnderTheField() {
        compose.setContent {
            PokeLedgerTheme {
                DeleteAccountDialog(
                    state = DeleteAccountUiState(
                        "bad",
                        problem = DeleteAccountProblem.WRONG_PASSWORD
                    ),
                    onPasswordChange = {},
                    onConfirm = {},
                    onDismiss = {}
                )
            }
        }

        compose.onNodeWithTag(MoreTags.DELETE_ACCOUNT_PASSWORD).assertIsDisplayed()
        compose.onNodeWithText("Mot de passe incorrect. Rien n’a été supprimé.").assertIsDisplayed()
    }

    @Test
    fun confirmingAsksForTheDeletion() {
        var confirmed = 0
        compose.setContent {
            PokeLedgerTheme {
                DeleteAccountDialog(
                    state = DeleteAccountUiState("secret"),
                    onPasswordChange = {},
                    onConfirm = { confirmed++ },
                    onDismiss = {}
                )
            }
        }

        compose.onNodeWithTag(MoreTags.DELETE_ACCOUNT_CONFIRM).performClick()

        assertEquals(1, confirmed)
    }
}
