package ca.cstjean.pokeledger.ui.register

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.auth.Account
import ca.cstjean.pokeledger.domain.auth.AuthRepository
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.LoginForm
import ca.cstjean.pokeledger.domain.auth.LoginResult
import ca.cstjean.pokeledger.domain.auth.RegisterResult
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.domain.auth.RegistrationRules
import ca.cstjean.pokeledger.domain.auth.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val repository: AuthRepository,
    private val sessions: SessionManager,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    // Only non-sensitive values survive process death; passwords stay in memory. The created
    // account survives too, so the user is not sent back to a form that would now be refused.
    private val mutableState = MutableStateFlow(
        RegisterUiState(
            email = savedStateHandle[KEY_EMAIL] ?: "",
            username = savedStateHandle[KEY_USERNAME] ?: "",
            account = restoredAccount()
        )
    )
    val state: StateFlow<RegisterUiState> = mutableState.asStateFlow()

    fun onEmailChange(value: String) {
        savedStateHandle[KEY_EMAIL] = value
        edit(RegistrationField.EMAIL) { copy(email = value) }
    }

    fun onUsernameChange(value: String) {
        savedStateHandle[KEY_USERNAME] = value
        edit(RegistrationField.USERNAME) { copy(username = value) }
    }

    // A new password makes a "passwords do not match" error on the confirmation obsolete.
    fun onPasswordChange(value: String) = edit(RegistrationField.PASSWORD) {
        val confirmation = RegistrationField.PASSWORD_CONFIRMATION
        val stale = fieldErrors[confirmation] == FieldError.MISMATCH
        copy(password = value, fieldErrors = if (stale) fieldErrors - confirmation else fieldErrors)
    }

    fun onPasswordConfirmationChange(value: String) =
        edit(RegistrationField.PASSWORD_CONFIRMATION) { copy(passwordConfirmation = value) }

    fun onTogglePasswordVisibility() = mutableState.update {
        it.copy(passwordVisible = !it.passwordVisible)
    }

    fun submit() {
        val current = mutableState.value
        // Ignore repeated taps while a request is running or once the account exists.
        if (current.isSubmitting || current.account != null) return
        val form = current.toForm()
        val errors = RegistrationRules.validate(form)
        if (errors.isNotEmpty()) {
            mutableState.update { it.copy(fieldErrors = errors, failure = null) }
            return
        }
        mutableState.update {
            it.copy(isSubmitting = true, fieldErrors = emptyMap(), failure = null)
        }
        viewModelScope.launch {
            val result = repository.register(form)
            if (result is RegisterResult.Success) {
                saveAccount(result.account)
                // Auth creates the account without a session (docs/api/auth.md): the app signs it in at
                // once with what was just typed, and the private screens open. If that fails, the
                // confirmation stays and « Continuer » opens the sign-in form.
                val login = repository.login(LoginForm(result.account.email, form.password))
                if (login is LoginResult.Success) sessions.start(login.session)
            }
            mutableState.update { it.withResult(result) }
        }
    }

    private fun saveAccount(account: Account) {
        savedStateHandle[KEY_ACCOUNT_ID] = account.id
        savedStateHandle[KEY_ACCOUNT_EMAIL] = account.email
        savedStateHandle[KEY_ACCOUNT_USERNAME] = account.username
    }

    // Restored only when the three values were saved.
    private fun restoredAccount(): Account? {
        val id = savedStateHandle.get<String>(KEY_ACCOUNT_ID)
        val email = savedStateHandle.get<String>(KEY_ACCOUNT_EMAIL)
        val username = savedStateHandle.get<String>(KEY_ACCOUNT_USERNAME)
        return if (id != null && email != null && username != null) {
            Account(id = id, email = email, username = username)
        } else {
            null
        }
    }

    private fun RegisterUiState.withResult(result: RegisterResult): RegisterUiState =
        when (result) {
            is RegisterResult.Success -> copy(
                isSubmitting = false,
                account = result.account,
                password = "",
                passwordConfirmation = ""
            )

            is RegisterResult.Rejected -> copy(isSubmitting = false, fieldErrors = result.errors)

            RegisterResult.TooManyRequests -> copy(
                isSubmitting = false,
                failure = RegisterFailure.TOO_MANY_REQUESTS
            )

            RegisterResult.NetworkError -> copy(
                isSubmitting = false,
                failure = RegisterFailure.NETWORK
            )

            RegisterResult.ServerError -> copy(
                isSubmitting = false,
                failure = RegisterFailure.SERVER
            )
        }

    /** Applies an edit, clears the error of the edited field and the network/server failure. */
    private fun edit(field: RegistrationField, change: RegisterUiState.() -> RegisterUiState) {
        mutableState.update { state ->
            val changed = state.change()
            changed.copy(fieldErrors = changed.fieldErrors - field, failure = null)
        }
    }

    private companion object {
        const val KEY_EMAIL = "register_email"
        const val KEY_USERNAME = "register_username"
        const val KEY_ACCOUNT_ID = "register_account_id"
        const val KEY_ACCOUNT_EMAIL = "register_account_email"
        const val KEY_ACCOUNT_USERNAME = "register_account_username"
    }
}
