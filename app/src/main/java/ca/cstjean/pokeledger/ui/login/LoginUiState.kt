package ca.cstjean.pokeledger.ui.login

import androidx.annotation.StringRes
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.LoginForm
import ca.cstjean.pokeledger.domain.auth.Secrets

enum class LoginField { IDENTIFIER, PASSWORD }

/** What went wrong with a sign-in attempt, and the message that tells the user. */
enum class LoginFailure(@StringRes val message: Int) {
    INVALID_CREDENTIALS(R.string.login_error_invalid_credentials),
    NETWORK(R.string.login_error_network),
    SERVER(R.string.login_error_server),
    TOO_MANY_REQUESTS(R.string.login_error_too_many_requests)
}

data class LoginUiState(
    val identifier: String = "",
    val password: String = "",
    val passwordVisible: Boolean = false,
    /** Fields left empty at submission. The sign-in form has no other local rule (docs/api/auth.md). */
    val missing: Set<LoginField> = emptySet(),
    val isSubmitting: Boolean = false,
    val failure: LoginFailure? = null
) {
    fun toForm() = LoginForm(identifier = identifier, password = password)

    override fun toString() = "LoginUiState(identifier=$identifier, password=${Secrets.MASK}, " +
        "passwordVisible=$passwordVisible, missing=$missing, isSubmitting=$isSubmitting, " +
        "failure=$failure)"
}
