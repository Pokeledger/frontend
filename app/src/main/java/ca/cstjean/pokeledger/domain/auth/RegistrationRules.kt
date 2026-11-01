package ca.cstjean.pokeledger.domain.auth

/**
 * Sign-up rules. They must stay identical to the Auth service rules documented in
 * docs/api/auth-register.md; the service remains the authority (uniqueness, normalization).
 */
object RegistrationRules {
    const val EMAIL_MAX_LENGTH = 254
    const val USERNAME_MIN_LENGTH = 3
    const val USERNAME_MAX_LENGTH = 20

    /** In Unicode code points (characters as the user sees them), like [...password].length in JS. */
    const val PASSWORD_MIN_LENGTH = 8

    /** In UTF-8 bytes, the bcrypt limit: an accented letter counts for 2, an emoji for 4. */
    const val PASSWORD_MAX_BYTES = 72

    private val emailPattern = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""")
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

    // Letters and digits are checked on code points, not UTF-16 chars, so the ones outside the
    // basic plane (𝐀, 𝟏) count too, as with \p{L} and \p{Nd} on the server.
    private fun passwordError(password: String): FieldError? = when {
        password.isEmpty() -> FieldError.REQUIRED
        password.codePointCount(0, password.length) < PASSWORD_MIN_LENGTH -> FieldError.TOO_SHORT
        password.encodeToByteArray().size > PASSWORD_MAX_BYTES -> FieldError.TOO_LONG
        password.codePoints().noneMatch(Character::isLetter) -> FieldError.MISSING_LETTER
        password.codePoints().noneMatch(Character::isDigit) -> FieldError.MISSING_DIGIT
        else -> null
    }

    private fun confirmationError(form: RegistrationForm): FieldError? = when {
        form.passwordConfirmation.isEmpty() -> FieldError.REQUIRED
        form.passwordConfirmation != form.password -> FieldError.MISMATCH
        else -> null
    }
}
