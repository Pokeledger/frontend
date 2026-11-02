package ca.cstjean.pokeledger.domain.auth

import android.icu.lang.UCharacter
import android.icu.lang.UProperty

/**
 * Sign-up rules. They must stay identical to the Auth service rules documented in
 * docs/api/auth.md; the service remains the authority (uniqueness, normalization).
 */
object RegistrationRules {
    const val EMAIL_MAX_LENGTH = 254
    const val USERNAME_MIN_LENGTH = 3
    const val USERNAME_MAX_LENGTH = 20

    /** Password lengths are in Unicode code points, like [...password].length in JS. */
    const val PASSWORD_MIN_LENGTH = 8
    const val PASSWORD_MAX_LENGTH = 128

    // Java's \s is ASCII only; \p{Z} and U+FEFF add the Unicode spaces that \s covers in JS.
    private val emailPattern =
        Regex("""^[^@\s\p{Z}\x{FEFF}]+@[^@\s\p{Z}\x{FEFF}]+\.[^@\s\p{Z}\x{FEFF}]+$""")
    private val usernamePattern = Regex("^[A-Za-z0-9_]+$")

    /** Returns the first error of each invalid field; an empty map means the form can be sent. */
    fun validate(form: RegistrationForm): Map<RegistrationField, FieldError> = buildMap {
        emailError(form.email.trim())?.let { put(RegistrationField.EMAIL, it) }
        usernameError(form.username.trim())?.let { put(RegistrationField.USERNAME, it) }
        passwordError(form.password)?.let { put(RegistrationField.PASSWORD, it) }
        confirmationError(form)?.let { put(RegistrationField.PASSWORD_CONFIRMATION, it) }
    }

    private fun emailError(email: String): FieldError? = when {
        email.isEmpty() -> FieldError.REQUIRED
        email.length > EMAIL_MAX_LENGTH -> FieldError.TOO_LONG
        !emailPattern.matches(email) -> FieldError.INVALID_FORMAT
        else -> null
    }

    private fun usernameError(username: String): FieldError? = when {
        username.isEmpty() -> FieldError.REQUIRED
        username.length < USERNAME_MIN_LENGTH -> FieldError.TOO_SHORT
        username.length > USERNAME_MAX_LENGTH -> FieldError.TOO_LONG
        !usernamePattern.matches(username) -> FieldError.INVALID_CHARACTERS
        else -> null
    }

    // No composition rule (letter, digit...): NIST SP 800-63B-4 forbids them, and so does the server.
    private fun passwordError(password: String): FieldError? {
        val length = password.codePointCount(0, password.length)
        return when {
            password.isEmpty() -> FieldError.REQUIRED
            length < PASSWORD_MIN_LENGTH -> FieldError.TOO_SHORT
            length > PASSWORD_MAX_LENGTH -> FieldError.TOO_LONG
            password.codePoints().anyMatch(::isRefusedInPassword) -> FieldError.INVALID_CHARACTERS
            else -> null
        }
    }

    /**
     * Emoji and pictographs (the same emoji can be typed several ways: skin tone, variant), control
     * and invisible characters, separators other than the plain space, and combining marks.
     */
    private fun isRefusedInPassword(codePoint: Int): Boolean =
        UCharacter.hasBinaryProperty(codePoint, UProperty.EXTENDED_PICTOGRAPHIC) ||
            UCharacter.hasBinaryProperty(codePoint, UProperty.EMOJI_MODIFIER) ||
            UCharacter.hasBinaryProperty(codePoint, UProperty.REGIONAL_INDICATOR) ||
            (codePoint != ' '.code && Character.getType(codePoint).toByte() in refusedTypes)

    private val refusedTypes = setOf(
        Character.CONTROL,
        Character.FORMAT,
        Character.SURROGATE,
        Character.PRIVATE_USE,
        // Not UNASSIGNED: it depends on the device's Unicode version, so an old phone would refuse
        // a recent character that the server accepts.
        Character.NON_SPACING_MARK,
        Character.COMBINING_SPACING_MARK,
        Character.ENCLOSING_MARK,
        Character.SPACE_SEPARATOR,
        Character.LINE_SEPARATOR,
        Character.PARAGRAPH_SEPARATOR
    )

    private fun confirmationError(form: RegistrationForm): FieldError? = when {
        form.passwordConfirmation.isEmpty() -> FieldError.REQUIRED
        form.passwordConfirmation != form.password -> FieldError.MISMATCH
        else -> null
    }
}
