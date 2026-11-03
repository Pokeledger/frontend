package ca.cstjean.pokeledger.ui.login

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.auth.AuthRepository
import ca.cstjean.pokeledger.domain.auth.LoginResult
import ca.cstjean.pokeledger.domain.auth.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val repository: AuthRepository,
    private val sessions: SessionManager,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    // Only the identifier survives process death; the password stays in memory.
    private val mutableState = MutableStateFlow(
        LoginUiState(identifier = savedStateHandle[KEY_IDENTIFIER] ?: "")
    )
    val state: StateFlow<LoginUiState> = mutableState.asStateFlow()

    fun onIdentifierChange(value: String) {
        savedStateHandle[KEY_IDENTIFIER] = value
        edit(LoginField.IDENTIFIER) { copy(identifier = value) }
    }

    fun onPasswordChange(value: String) = edit(LoginField.PASSWORD) { copy(password = value) }

    fun onTogglePasswordVisibility() = mutableState.update {
        it.copy(passwordVisible = !it.passwordVisible)
    }

    /** Fills the identifier (the email of a new account) unless the user already typed one. */
    fun prefill(identifier: String) {
        if (mutableState.value.identifier.isEmpty()) onIdentifierChange(identifier)
    }

    fun submit() {
        val current = mutableState.value
        // Ignore repeated taps while a request is running.
        if (current.isSubmitting) return
        val missing = buildSet {
            if (current.identifier.isBlank()) add(LoginField.IDENTIFIER)
            if (current.password.isEmpty()) add(LoginField.PASSWORD)
        }
        if (missing.isNotEmpty()) {
            mutableState.update { it.copy(missing = missing, failure = null) }
            return
        }
        mutableState.update { it.copy(isSubmitting = true, missing = emptySet(), failure = null) }
        viewModelScope.launch {
            val result = repository.login(current.toForm())
            if (result is LoginResult.Success) sessions.start(result.session)
            mutableState.update { it.withResult(result) }
        }
    }

    private fun LoginUiState.withResult(result: LoginResult): LoginUiState = when (result) {
        // The password is not kept once it has been used.
        is LoginResult.Success -> copy(isSubmitting = false, password = "")

        LoginResult.InvalidCredentials ->
            copy(isSubmitting = false, failure = LoginFailure.INVALID_CREDENTIALS)

        LoginResult.TooManyRequests ->
            copy(isSubmitting = false, failure = LoginFailure.TOO_MANY_REQUESTS)

        LoginResult.NetworkError -> copy(isSubmitting = false, failure = LoginFailure.NETWORK)

        LoginResult.ServerError -> copy(isSubmitting = false, failure = LoginFailure.SERVER)
    }

    /** Applies an edit, clears the error of the edited field and the failure message. */
    private fun edit(field: LoginField, change: LoginUiState.() -> LoginUiState) {
        mutableState.update { state ->
            val changed = state.change()
            changed.copy(missing = changed.missing - field, failure = null)
        }
    }

    private companion object {
        const val KEY_IDENTIFIER = "login_identifier"
    }
}
