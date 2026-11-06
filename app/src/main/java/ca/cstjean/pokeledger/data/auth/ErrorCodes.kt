package ca.cstjean.pokeledger.data.auth

import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.RegistrationField

internal fun registrationFieldOf(name: String): RegistrationField? = when (name) {
    "email" -> RegistrationField.EMAIL
    "username" -> RegistrationField.USERNAME
    "password" -> RegistrationField.PASSWORD
    else -> null
}

// MISMATCH only exists in the form; any code the app does not know becomes UNKNOWN.
internal fun fieldErrorOf(code: String): FieldError =
    FieldError.entries.firstOrNull { it.name == code && it != FieldError.MISMATCH }
        ?: FieldError.UNKNOWN
