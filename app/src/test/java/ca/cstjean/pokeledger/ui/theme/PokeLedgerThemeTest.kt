package ca.cstjean.pokeledger.ui.theme

import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PokeLedgerThemeTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val base = ApplicationProvider.getApplicationContext<Context>()
        .resources.configuration

    private fun configuration(night: Boolean) = Configuration(base).apply {
        val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
    }

    @Test
    fun defaultTheme_followsTheSystemDarkMode() {
        var current by mutableStateOf(configuration(night = false))
        var background = Color.Unspecified
        composeRule.setContent {
            CompositionLocalProvider(LocalConfiguration provides current) {
                PokeLedgerTheme { background = MaterialTheme.colorScheme.background }
            }
        }
        composeRule.runOnIdle { assertEquals(EeveeLight.background, background) }

        current = configuration(night = true)

        composeRule.runOnIdle { assertEquals(EeveeDark.background, background) }
    }

    @Test
    fun explicitDarkTheme_overridesTheSystem() {
        var background = Color.Unspecified
        composeRule.setContent {
            CompositionLocalProvider(LocalConfiguration provides configuration(night = false)) {
                PokeLedgerTheme(appTheme = AppTheme.EEVEE, darkTheme = true) {
                    background = MaterialTheme.colorScheme.background
                }
            }
        }

        composeRule.runOnIdle { assertEquals(EeveeDark.background, background) }
    }
}
