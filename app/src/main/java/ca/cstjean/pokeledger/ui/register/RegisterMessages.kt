package ca.cstjean.pokeledger.ui.register

import androidx.annotation.StringRes
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.FieldError.ALREADY_USED
import ca.cstjean.pokeledger.domain.auth.FieldError.INVALID_CHARACTERS
import ca.cstjean.pokeledger.domain.auth.FieldError.INVALID_FORMAT
import ca.cstjean.pokeledger.domain.auth.FieldError.MISSING_DIGIT
import ca.cstjean.pokeledger.domain.auth.FieldError.MISSING_LETTER
import ca.cstjean.pokeledger.domain.auth.FieldError.TOO_LONG
import ca.cstjean.pokeledger.domain.auth.FieldError.TOO_SHORT
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.domain.auth.RegistrationField.EMAIL
import ca.cstjean.pokeledger.domain.auth.RegistrationField.PASSWORD
import ca.cstjean.pokeledger.domain.auth.RegistrationField.USERNAME
import ca.cstjean.pokeledger.domain.auth.RegistrationRules

private val fieldMessages: Map<Pair<RegistrationField, FieldError>, Int> = mapOf(
    (EMAIL to INVALID_FORMAT) to R.string.register_error_email_format,
    (EMAIL to TOO_LONG) to R.string.register_error_email_too_long,
    (EMAIL to ALREADY_USED) to R.string.register_error_email_taken,
    (USERNAME to TOO_SHORT) to R.string.register_error_username_too_short,
    (USERNAME to TOO_LONG) to R.string.register_error_username_too_long,
    (USERNAME to INVALID_CHARACTERS) to R.string.register_error_username_characters,
    (USERNAME to ALREADY_USED) to R.string.register_error_username_taken,
    (PASSWORD to TOO_SHORT) to R.string.register_error_password_too_short,
    (PASSWORD to TOO_LONG) to R.string.register_error_password_too_long,
    (PASSWORD to MISSING_LETTER) to R.string.register_error_password_letter,
    (PASSWORD to MISSING_DIGIT) to R.string.register_error_password_digit
)

/** Message shown under [field] for [error]; its arguments are [lengthLimits] of the field. */
@StringRes
internal fun errorMessage(field: RegistrationField, error: FieldError): Int = when (error) {
    FieldError.REQUIRED -> R.string.register_error_required
    FieldError.MISMATCH -> R.string.register_error_password_mismatch
    else -> fieldMessages[field to error] ?: R.string.register_error_invalid
}

/** Minimum and maximum length of [field], passed to every message so translations can quote them. */
internal fun lengthLimits(field: RegistrationField): Pair<Int, Int> = when (field) {
    EMAIL -> 0 to RegistrationRules.EMAIL_MAX_LENGTH

    USERNAME -> RegistrationRules.USERNAME_MIN_LENGTH to RegistrationRules.USERNAME_MAX_LENGTH

    PASSWORD, RegistrationField.PASSWORD_CONFIRMATION ->
        RegistrationRules.PASSWORD_MIN_LENGTH to RegistrationRules.PASSWORD_MAX_LENGTH
}
