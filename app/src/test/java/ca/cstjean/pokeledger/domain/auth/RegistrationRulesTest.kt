package ca.cstjean.pokeledger.domain.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistrationRulesTest {
    // Test values only; no real secret is used in the tests.
    private val valid = RegistrationForm(
        email = "ash@example.com",
        username = "ash_ketchum",
        password = "Pikachu25",
        passwordConfirmation = "Pikachu25"
    )

    private fun errorsOf(form: RegistrationForm) = RegistrationRules.validate(form)

    @Test
    fun validForm_hasNoError() {
        assertTrue(errorsOf(valid).isEmpty())
    }

    @Test
    fun emptyForm_reportsEveryFieldAsRequired() {
        val errors = errorsOf(RegistrationForm("", "", "", ""))
        assertEquals(RegistrationField.entries.associateWith { FieldError.REQUIRED }, errors)
    }

    @Test
    fun blankEmailAndUsername_areRequired() {
        val errors = errorsOf(valid.copy(email = "   ", username = "  "))
        assertEquals(FieldError.REQUIRED, errors[RegistrationField.EMAIL])
        assertEquals(FieldError.REQUIRED, errors[RegistrationField.USERNAME])
    }

    @Test
    fun emailSurroundedBySpaces_isAccepted() {
        assertTrue(errorsOf(valid.copy(email = "  ash@example.com ")).isEmpty())
    }

    @Test
    fun malformedEmails_areRejected() {
        listOf(
            "ash",
            "ash@",
            "@example.com",
            "ash@example",
            "ash @example.com",
            "a@b@example.com"
        ).forEach {
            assertEquals(
                it,
                FieldError.INVALID_FORMAT,
                errorsOf(valid.copy(email = it))[RegistrationField.EMAIL]
            )
        }
    }

    @Test
    fun emailLength_isLimited() {
        val domain = "@example.com"
        val longest = "a".repeat(RegistrationRules.EMAIL_MAX_LENGTH - domain.length) + domain
        assertTrue(errorsOf(valid.copy(email = longest)).isEmpty())
        assertEquals(
            FieldError.TOO_LONG,
            errorsOf(valid.copy(email = "a$longest"))[RegistrationField.EMAIL]
        )
    }

    @Test
    fun usernameLength_boundaries() {
        val min = RegistrationRules.USERNAME_MIN_LENGTH
        val max = RegistrationRules.USERNAME_MAX_LENGTH
        assertTrue(errorsOf(valid.copy(username = "a".repeat(min))).isEmpty())
        assertTrue(errorsOf(valid.copy(username = "a".repeat(max))).isEmpty())
        assertEquals(
            FieldError.TOO_SHORT,
            errorsOf(valid.copy(username = "a".repeat(min - 1)))[RegistrationField.USERNAME]
        )
        assertEquals(
            FieldError.TOO_LONG,
            errorsOf(valid.copy(username = "a".repeat(max + 1)))[RegistrationField.USERNAME]
        )
    }

    @Test
    fun usernameWithOtherCharacters_isRejected() {
        listOf("ash ketchum", "ash-k", "ash.k", "évoli").forEach {
            assertEquals(
                it,
                FieldError.INVALID_CHARACTERS,
                errorsOf(valid.copy(username = it))[RegistrationField.USERNAME]
            )
        }
    }

    @Test
    fun passwordLength_boundaries() {
        val min = "Abc12345".take(RegistrationRules.PASSWORD_MIN_LENGTH)
        val max = "a1".repeat(RegistrationRules.PASSWORD_MAX_BYTES / 2)
        val tooShort = min.dropLast(1)
        assertTrue(errorsOf(valid.copy(password = min, passwordConfirmation = min)).isEmpty())
        assertTrue(errorsOf(valid.copy(password = max, passwordConfirmation = max)).isEmpty())
        assertEquals(
            FieldError.TOO_SHORT,
            errorsOf(valid.copy(password = tooShort))[RegistrationField.PASSWORD]
        )
        assertEquals(
            FieldError.TOO_LONG,
            errorsOf(valid.copy(password = max + "a"))[RegistrationField.PASSWORD]
        )
    }

    @Test
    fun passwordMinimum_isCountedInCodePoints() {
        // 🎴 is 2 UTF-16 chars but 1 code point: "a1🎴🎴🎴" is 8 chars but only 5 code points.
        val fiveCodePoints = "a1" + "🎴".repeat(3)
        val eightCodePoints = "a1" + "🎴".repeat(6)
        assertEquals(
            FieldError.TOO_SHORT,
            errorsOf(valid.copy(password = fiveCodePoints))[RegistrationField.PASSWORD]
        )
        assertTrue(
            errorsOf(valid.copy(password = eightCodePoints, passwordConfirmation = eightCodePoints))
                .isEmpty()
        )
    }

    @Test
    fun lettersAndDigitsOutsideTheBasicPlane_count() {
        // 𝐀 (U+1D400) and 𝟏 (U+1D7CF) are each a surrogate pair in UTF-16.
        val onlyMathLetter = "12345678𝐀"
        val onlyMathDigit = "abcdefgh𝟏"
        val accentsAndArabicDigit = "Évoliçé٣"
        listOf(onlyMathLetter, onlyMathDigit, accentsAndArabicDigit).forEach {
            assertTrue(it, errorsOf(valid.copy(password = it, passwordConfirmation = it)).isEmpty())
        }
    }

    @Test
    fun passwordMaximum_isCountedInUtf8Bytes() {
        // "é" takes 2 bytes: 1 + 35 × 2 = 71 bytes fits, 1 + 36 × 2 = 73 bytes does not.
        val fits = "1" + "é".repeat(35)
        val tooLong = "1" + "é".repeat(36)
        assertTrue(errorsOf(valid.copy(password = fits, passwordConfirmation = fits)).isEmpty())
        assertEquals(
            FieldError.TOO_LONG,
            errorsOf(valid.copy(password = tooLong))[RegistrationField.PASSWORD]
        )
        // An emoji takes 4 bytes: 2 + 18 × 4 = 74 bytes, although it is only 38 UTF-16 chars.
        val emojis = "a1" + "🎴".repeat(18)
        assertEquals(
            FieldError.TOO_LONG,
            errorsOf(valid.copy(password = emojis))[RegistrationField.PASSWORD]
        )
    }

    @Test
    fun passwordComposition_requiresLetterAndDigit() {
        assertEquals(
            FieldError.MISSING_LETTER,
            errorsOf(valid.copy(password = "12345678"))[RegistrationField.PASSWORD]
        )
        assertEquals(
            FieldError.MISSING_DIGIT,
            errorsOf(valid.copy(password = "abcdefgh"))[RegistrationField.PASSWORD]
        )
    }

    @Test
    fun confirmation_mustMatch() {
        val errors = errorsOf(valid.copy(passwordConfirmation = "Pikachu26"))
        assertEquals(mapOf(RegistrationField.PASSWORD_CONFIRMATION to FieldError.MISMATCH), errors)
    }
}
