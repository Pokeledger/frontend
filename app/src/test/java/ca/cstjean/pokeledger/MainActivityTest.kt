package ca.cstjean.pokeledger

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Runs on the JVM with Robolectric so the CI can test Compose UI without an emulator.
@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val activityRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launch_showsAppName() {
        activityRule.onNodeWithText("PokeLedger").assertIsDisplayed()
    }
}

@RunWith(AndroidJUnit4::class)
class PlaceholderScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun darkTheme_showsAppName() {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = true) {
                PlaceholderScreen()
            }
        }
        composeRule.onNodeWithText("PokeLedger").assertIsDisplayed()
    }
}
