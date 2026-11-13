package ca.cstjean.pokeledger.domain.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileRulesTest {
    @Test
    fun theContactMessageIsCountedInCodePoints_upTo500() {
        // An emoji is two UTF-16 chars but one code point.
        val atLimit = "🎴".repeat(ProfileRules.CONTACT_MESSAGE_MAX_LENGTH)

        assertTrue(ProfileRules.validate(ProfileDraft(ProfileVisibility.PUBLIC, atLimit)).isEmpty())
        assertEquals(
            mapOf(ProfileField.CONTACT_MESSAGE to ProfileFieldError.TOO_LONG),
            ProfileRules.validate(ProfileDraft(ProfileVisibility.PUBLIC, "$atLimit!"))
        )
    }

    @Test
    fun normalizeTrimsTheMessage_andKeepsTheVisibility() {
        assertEquals(
            ProfileDraft(ProfileVisibility.PRIVATE, "Discord"),
            ProfileRules.normalize(ProfileDraft(ProfileVisibility.PRIVATE, "  Discord \n"))
        )
    }
}
