package ca.cstjean.pokeledger.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class LocalBackendAccessTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun android16_doesNotGateTheApplication() {
        compose.setContent {
            LocalBackendAccess { Text("Backend content") }
        }
        compose.onNodeWithText("Backend content").assertIsDisplayed()
        compose.onNodeWithText("Autoriser le réseau local").assertDoesNotExist()
    }

    @Test
    fun rationale_requestsAccessOnlyOnExplicitAction() {
        var requests = 0
        compose.setContent {
            PokeLedgerTheme {
                LocalBackendPermissionScreen(false, false, { requests++ }, {})
            }
        }
        assertEquals(0, requests)
        compose.onNodeWithText("Serveur de développement").assertIsDisplayed()
        compose.onNodeWithText("Autoriser le réseau local").performClick()
        assertEquals(1, requests)
    }

    @Test
    fun refusal_allowsAnotherRequest() {
        var requests = 0
        compose.setContent {
            PokeLedgerTheme {
                LocalBackendPermissionScreen(true, false, { requests++ }, {})
            }
        }
        compose.onNodeWithText(
            "Accès au réseau local refusé.",
            substring = true
        ).assertIsDisplayed()
        compose.onNodeWithText("Autoriser le réseau local").performClick()
        assertEquals(1, requests)
    }

    @Test
    fun permanentRefusal_opensSettingsInsteadOfRequestingAgain() {
        var requests = 0
        var settings = 0
        compose.setContent {
            PokeLedgerTheme {
                LocalBackendPermissionScreen(true, true, { requests++ }, { settings++ })
            }
        }
        compose.onNodeWithText("Autoriser le réseau local").assertDoesNotExist()
        compose.onNodeWithText("Ouvrir les paramètres").performClick()
        assertEquals(0, requests)
        assertEquals(1, settings)
    }
}
