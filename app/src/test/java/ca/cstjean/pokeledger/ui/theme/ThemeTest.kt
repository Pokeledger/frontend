package ca.cstjean.pokeledger.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeTest {
    @Test
    fun eevee_usesTheMockUpColors() {
        val light = AppTheme.EEVEE.light.toColorScheme(dark = false)
        assertEquals(Color(0xFFFAF5EE), light.background)
        assertEquals(Color(0xFFF1E6D6), light.surfaceContainer)
        assertEquals(Color(0xFFE3C9A3), light.surfaceContainerHighest)
        assertEquals(Color(0xFFC99A64), light.primary)
        assertEquals(Color(0xFF2E2013), light.onBackground)

        val dark = AppTheme.EEVEE.dark.toColorScheme(dark = true)
        assertEquals(Color(0xFF1E1610), dark.background)
        assertEquals(Color(0xFF2A1F16), dark.surfaceContainer)
        assertEquals(Color(0xFF3A2B1E), dark.surfaceContainerHighest)
        assertEquals(Color(0xFF7A5636), dark.primary)
        assertEquals(Color(0xFFF6EEE3), dark.onBackground)
    }

    @Test
    fun everyTheme_keepsTextReadable() {
        val palettes = AppTheme.entries.flatMap { theme ->
            listOf("$theme light" to theme.light, "$theme dark" to theme.dark)
        }
        palettes.forEach { (name, palette) -> assertPaletteReadable(name, palette) }
    }

    @Test
    fun nineThemes_eeveeFirstAndAllDistinct() {
        assertEquals(9, AppTheme.entries.size)
        assertEquals(AppTheme.EEVEE, AppTheme.entries.first())
        assertEquals(9, AppTheme.entries.map { it.key }.toSet().size)
        assertEquals(9, AppTheme.entries.map { it.light.accent }.toSet().size)
        assertEquals(9, AppTheme.entries.map { it.dark.accent }.toSet().size)
    }

    @Test
    fun vaporeon_lightFieldIsDarkerThanGlaceon() {
        assertTrue(
            AppTheme.VAPOREON.light.field.luminance() < AppTheme.GLACEON.light.field.luminance()
        )
    }

    @Test
    fun vaporeon_isDarkerAndDistinctFromGlaceon() {
        listOf(
            AppTheme.VAPOREON.light to AppTheme.GLACEON.light,
            AppTheme.VAPOREON.dark to AppTheme.GLACEON.dark
        ).forEach { (vaporeon, glaceon) ->
            assertTrue(vaporeon.accent.luminance() < glaceon.accent.luminance())
            assertTrue(hueDistance(vaporeon.accent, glaceon.accent) >= MIN_HUE_GAP)
        }
    }

    @Test
    fun fromKey_fallsBackToEevee() {
        assertEquals(AppTheme.EEVEE, AppTheme.fromKey(null))
        assertEquals(AppTheme.EEVEE, AppTheme.fromKey("unknown"))
        AppTheme.entries.forEach { assertEquals(it, AppTheme.fromKey(it.key)) }
    }

    private fun hueDistance(a: Color, b: Color): Float {
        val hues = listOf(a, b).map { c ->
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(c.toArgb(), hsv)
            hsv[0]
        }
        val d = kotlin.math.abs(hues[0] - hues[1])
        return minOf(d, 360f - d)
    }

    private fun assertPaletteReadable(name: String, palette: ThemePalette) {
        val surfaces = mapOf(
            "background" to palette.background,
            "panel" to palette.panel,
            "field" to palette.field
        )
        val texts = mapOf(
            "text" to palette.text,
            "textMuted" to palette.textMuted,
            "accentText" to palette.accentText,
            "error" to palette.error
        )
        for ((textName, text) in texts) {
            for ((surfaceName, surface) in surfaces) {
                assertReadable("$name $textName on $surfaceName", text, surface)
            }
        }
        assertReadable("$name onAccent on accent", palette.onAccent, palette.accent)
    }

    private fun assertReadable(what: String, foreground: Color, background: Color) {
        val (light, dark) =
            listOf(foreground.luminance(), background.luminance()).sortedDescending()
        val contrast = (light + 0.05f) / (dark + 0.05f)
        assertTrue(
            "$what: contrast $contrast < $MIN_TEXT_CONTRAST",
            contrast >= MIN_TEXT_CONTRAST
        )
    }

    private companion object {
        /** WCAG AA for normal text. */
        const val MIN_TEXT_CONTRAST = 4.5f
        const val MIN_HUE_GAP = 20f
    }
}
