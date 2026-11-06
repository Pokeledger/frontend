package ca.cstjean.pokeledger.ui.common

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.SearchInputError
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CardMessagesTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun anUnknownRarity_preservesTheProvidersText() {
        composeRule.setContent {
            PokeLedgerTheme { Text(rarityLabel("ACE SPEC Rare")) }
        }

        composeRule.onNodeWithText("ACE SPEC Rare").assertIsDisplayed()
    }

    @Test
    fun anInvalidCollectorNumber_explainsTheAcceptedFormat() {
        composeRule.setContent {
            PokeLedgerTheme { Text(searchErrorMessage(SearchInputError.INVALID_COLLECTOR_NUMBER)) }
        }

        composeRule.onNodeWithText(
            "Utilisez seulement des lettres, des chiffres, « / » et « - », 16 caractères au plus."
        ).assertIsDisplayed()
    }

    @Test
    fun anExpiredSession_hasItsOwnMessage() {
        assertEquals(
            R.string.request_error_session_expired,
            requestFailureMessage(RequestFailure.SESSION_EXPIRED)
        )
    }
}
