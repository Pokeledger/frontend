package ca.cstjean.pokeledger.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
