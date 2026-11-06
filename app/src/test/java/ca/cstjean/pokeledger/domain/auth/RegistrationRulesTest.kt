package ca.cstjean.pokeledger.domain.auth

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

// Robolectric provides android.icu, used to recognize emoji.
@RunWith(AndroidJUnit4::class)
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
            "ash\u00A0k@example.com", // no-break space
            "ash@exa\u3000mple.com", // ideographic space
            "ash@example.c\uFEFFom", // zero-width no-break space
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
        val min = "a".repeat(RegistrationRules.PASSWORD_MIN_LENGTH)
        val max = "a".repeat(RegistrationRules.PASSWORD_MAX_LENGTH)
        assertTrue(errorsOf(valid.copy(password = min, passwordConfirmation = min)).isEmpty())
        assertTrue(errorsOf(valid.copy(password = max, passwordConfirmation = max)).isEmpty())
        assertEquals(
            FieldError.TOO_SHORT,
            errorsOf(valid.copy(password = min.dropLast(1)))[RegistrationField.PASSWORD]
        )
        assertEquals(
            FieldError.TOO_LONG,
            errorsOf(valid.copy(password = max + "a"))[RegistrationField.PASSWORD]
        )
    }

    @Test
    fun passwordLength_isCountedInCodePoints() {
        // 𝐀 (U+1D400) is 2 UTF-16 chars but 1 code point; é takes 2 bytes in UTF-8.
        val sevenCodePoints = "𝐀".repeat(7)
        val maxCodePoints = "𝐀é".repeat(RegistrationRules.PASSWORD_MAX_LENGTH / 2)
        assertEquals(
            FieldError.TOO_SHORT,
            errorsOf(valid.copy(password = sevenCodePoints))[RegistrationField.PASSWORD]
        )
        assertTrue(
            errorsOf(valid.copy(password = maxCodePoints, passwordConfirmation = maxCodePoints))
                .isEmpty()
        )
    }

    @Test
    fun passwordWithoutLetterOrDigit_isAccepted() {
        // U+0378 is unassigned: left to the server, whose Unicode version may be newer.
        val passwords = listOf(
            "12345678",
            "abcdefgh",
            "une phrase",
            "Évoliçé٣ж",
            "!@#\$%^&*()€°",
            "pikachu \u0378"
        )
        passwords.forEach {
            assertTrue(it, errorsOf(valid.copy(password = it, passwordConfirmation = it)).isEmpty())
        }
    }

    @Test
    fun passwordWithEmojiOrInvisibleCharacters_isRejected() {
        listOf(
            "😀", // emoji
            "👍🏽", // emoji with a skin tone
            "🇨🇦", // flag (regional indicators)
            "♥", // pictograph without emoji presentation
            "☺",
            "©", // Extended_Pictographic in Unicode, although it predates emoji
            "\u2764\uFE0F", // ❤\uFE0F with its variation selector
            "\t", // control
            "\n",
            "\u200B", // zero-width space
            "\u00A0", // no-break space
            "e\u0301", // combining acute accent
            "\uE000" // private use
        ).forEach {
            val password = "pikachu $it"
            assertEquals(
                it,
                FieldError.INVALID_CHARACTERS,
                errorsOf(valid.copy(password = password))[RegistrationField.PASSWORD]
            )
        }
    }

    @Test
    fun confirmation_mustMatch() {
        val errors = errorsOf(valid.copy(passwordConfirmation = "Pikachu26"))
        assertEquals(mapOf(RegistrationField.PASSWORD_CONFIRMATION to FieldError.MISMATCH), errors)
    }
}
