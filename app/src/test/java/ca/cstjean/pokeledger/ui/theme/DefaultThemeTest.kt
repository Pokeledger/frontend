package ca.cstjean.pokeledger.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-notnight")
class DefaultThemeTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun defaultTheme_usesTheAccessibleEeveePalette() {
        rule.setContent {
            PokeLedgerTheme {
                assertPaletteEquals(
                    AppTheme.EEVEE.light.toColorScheme(dark = false),
                    MaterialTheme.colorScheme
                )
            }
        }
    }

    @Test
    fun darkTheme_usesTheAccessibleEeveePalette() {
        rule.setContent {
            PokeLedgerTheme(darkTheme = true) {
                assertPaletteEquals(
                    AppTheme.EEVEE.dark.toColorScheme(dark = true),
                    MaterialTheme.colorScheme
                )
            }
        }
    }

    private fun assertPaletteEquals(expected: ColorScheme, actual: ColorScheme) {
        assertEquals(expected.primary, actual.primary)
        assertEquals(expected.onPrimary, actual.onPrimary)
        assertEquals(expected.secondary, actual.secondary)
        assertEquals(expected.onSecondary, actual.onSecondary)
        assertEquals(expected.surfaceContainer, actual.surfaceContainer)
        assertEquals(expected.surfaceContainerHighest, actual.surfaceContainerHighest)
        assertEquals(expected.error, actual.error)
    }
}
