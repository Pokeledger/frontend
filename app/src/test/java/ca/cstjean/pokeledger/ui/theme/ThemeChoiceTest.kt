package ca.cstjean.pokeledger.ui.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeChoiceTest {
    @Test
    fun withoutAChosenMode_thePhoneDecides() {
        assertTrue(ThemeChoice().isDark(systemDark = true))
        assertFalse(ThemeChoice().isDark(systemDark = false))
    }

    @Test
    fun aChosenMode_winsOverThePhone_forTheScreenAndTheSystemBars() {
        assertFalse(ThemeChoice(dark = false).isDark(systemDark = true))
        assertTrue(ThemeChoice(dark = true).isDark(systemDark = false))
    }
}
