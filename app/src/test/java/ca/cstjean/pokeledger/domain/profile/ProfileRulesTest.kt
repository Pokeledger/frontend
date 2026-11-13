package ca.cstjean.pokeledger.domain.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileRulesTest {
    @Test
    fun optionalWhitespaceValues_normalizeToEmpty() {
        assertEquals(
            ProfileDraft("", ""),
            ProfileRules.normalize(ProfileDraft("  ", "\n "))
        )
    }

    @Test
    fun lengthsCountUnicodeCodePoints_andAllowTheLimit() {
        val valid = ProfileDraft("😀".repeat(ProfileRules.DISPLAY_NAME_MAX_LENGTH), "b".repeat(160))
        val invalid = ProfileDraft(
            "😀".repeat(ProfileRules.DISPLAY_NAME_MAX_LENGTH + 1),
            "b".repeat(ProfileRules.BIO_MAX_LENGTH + 1)
        )

        assertTrue(ProfileRules.validate(valid).isEmpty())
        assertEquals(
            mapOf(
                ProfileField.DISPLAY_NAME to ProfileFieldError.TOO_LONG,
                ProfileField.BIO to ProfileFieldError.TOO_LONG
            ),
            ProfileRules.validate(invalid)
        )
    }
}
