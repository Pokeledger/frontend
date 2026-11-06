package ca.cstjean.pokeledger.ui.register

import ca.cstjean.pokeledger.domain.auth.Account
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.domain.auth.RegistrationForm
import ca.cstjean.pokeledger.domain.auth.Secrets

enum class RegisterFailure { NETWORK, SERVER, TOO_MANY_REQUESTS }

data class RegisterUiState(
    val email: String = "",
    val username: String = "",
    val password: String = "",
    val passwordConfirmation: String = "",
    val passwordVisible: Boolean = false,
    val fieldErrors: Map<RegistrationField, FieldError> = emptyMap(),
    val isSubmitting: Boolean = false,
    val failure: RegisterFailure? = null,
    /** Set once the Auth service confirmed the creation. */
    val account: Account? = null
) {
    fun toForm() = RegistrationForm(
        email = email,
        username = username,
        password = password,
        passwordConfirmation = passwordConfirmation
    )

    override fun toString() =
        "RegisterUiState(email=$email, username=$username, password=${Secrets.MASK}, " +
            "passwordConfirmation=${Secrets.MASK}, passwordVisible=$passwordVisible, " +
            "fieldErrors=$fieldErrors, isSubmitting=$isSubmitting, failure=$failure, account=$account)"
}
