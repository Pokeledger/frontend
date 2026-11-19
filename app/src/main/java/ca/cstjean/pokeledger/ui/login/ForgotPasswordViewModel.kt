package ca.cstjean.pokeledger.ui.login

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.PasswordRecoveryRepository
import ca.cstjean.pokeledger.domain.auth.PasswordResetForm
import ca.cstjean.pokeledger.domain.auth.RecoveryResult
import ca.cstjean.pokeledger.domain.auth.RecoveryRules
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.domain.auth.RegistrationRules
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RecoveryStep { REQUEST, RESET, SUCCESS }

data class ForgotPasswordUiState(
    val email: String = "",
    val code: String = "",
    val password: String = "",
    val confirmation: String = "",
    val passwordVisible: Boolean = false,
    val step: RecoveryStep = RecoveryStep.REQUEST,
    val isSubmitting: Boolean = false,
    val errors: Map<RegistrationField, FieldError> = emptyMap(),
    val codeError: FieldError? = null,
    val failure: RecoveryResult? = null
) {
    override fun toString() = "ForgotPasswordUiState(step=$step, isSubmitting=$isSubmitting)"
}

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(
    private val repository: PasswordRecoveryRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        ForgotPasswordUiState(
            email = savedStateHandle[EMAIL] ?: "",
            step = if (savedStateHandle.get<Boolean>(CODE_REQUESTED) == true) {
                RecoveryStep.RESET
            } else {
                RecoveryStep.REQUEST
            }
        )
    )
    val state = mutableState.asStateFlow()
    private var request: Job? = null

    fun onCodeChange(value: String) = edit { copy(code = value, codeError = null) }

    fun onFieldChange(field: RegistrationField, value: String) = edit {
        val changed = when (field) {
            RegistrationField.EMAIL -> if (step == RecoveryStep.REQUEST) {
                savedStateHandle[EMAIL] = value
                copy(email = value)
            } else {
                this
            }

            RegistrationField.PASSWORD -> copy(password = value)

            RegistrationField.PASSWORD_CONFIRMATION -> copy(confirmation = value)

            RegistrationField.USERNAME -> error("No username in password recovery")
        }
        changed.copy(errors = errors - field)
    }

    fun togglePasswordVisibility() = edit { copy(passwordVisible = !passwordVisible) }

    fun changeEmail() {
        if (state.value.isSubmitting) return
        savedStateHandle[CODE_REQUESTED] = false
        mutableState.value = ForgotPasswordUiState(email = state.value.email)
    }

    fun requestCode() {
        val current = state.value
        if (current.isSubmitting || current.step == RecoveryStep.SUCCESS) return
        val error = RegistrationRules.emailError(current.email.trim())
        if (error != null) {
            mutableState.update { it.copy(errors = mapOf(RegistrationField.EMAIL to error)) }
            return
        }
        start {
            val result = repository.requestCode(current.email)
            if (result == RecoveryResult.Success) {
                savedStateHandle[CODE_REQUESTED] = true
                mutableState.update {
                    it.copy(
                        step = RecoveryStep.RESET,
                        email = current.email.trim(),
                        code = "",
                        codeError = null,
                        isSubmitting = false
                    )
                }
            } else {
                mutableState.update { it.copy(isSubmitting = false, failure = result) }
            }
        }
    }

    fun submit() {
        val current = state.value
        if (current.isSubmitting || current.step == RecoveryStep.SUCCESS) return
        if (current.step == RecoveryStep.REQUEST) {
            requestCode()
        } else {
            resetPassword(current)
        }
    }

    private fun resetPassword(current: ForgotPasswordUiState) {
        val errors = buildMap {
            RegistrationRules.passwordError(current.password)?.let {
                put(RegistrationField.PASSWORD, it)
            }
            when {
                current.confirmation.isEmpty() ->
                    put(RegistrationField.PASSWORD_CONFIRMATION, FieldError.REQUIRED)

                current.confirmation != current.password ->
                    put(RegistrationField.PASSWORD_CONFIRMATION, FieldError.MISMATCH)
            }
        }
        val codeError = RecoveryRules.codeError(current.code.trim())
        if (errors.isNotEmpty() || codeError != null) {
            mutableState.update { it.copy(errors = errors, codeError = codeError, failure = null) }
            return
        }
        start {
            val result = repository.resetPassword(
                PasswordResetForm(current.email, current.code, current.password)
            )
            mutableState.update {
                when (result) {
                    RecoveryResult.Success -> ForgotPasswordUiState(
                        email = current.email,
                        step = RecoveryStep.SUCCESS
                    )

                    is RecoveryResult.InvalidPassword -> it.copy(
                        isSubmitting = false,
                        errors = mapOf(RegistrationField.PASSWORD to result.error)
                    )

                    is RecoveryResult.InvalidCodeField -> it.copy(
                        isSubmitting = false,
                        codeError = result.error
                    )

                    else -> it.copy(isSubmitting = false, failure = result)
                }
            }
            if (result == RecoveryResult.Success) savedStateHandle[CODE_REQUESTED] = false
        }
    }

    /** The activity owns public ViewModels; closing this visit must still erase its secrets. */
    fun clear() {
        request?.cancel()
        mutableState.value = ForgotPasswordUiState()
        savedStateHandle.remove<String>(EMAIL)
        savedStateHandle.remove<Boolean>(CODE_REQUESTED)
    }

    private fun edit(change: ForgotPasswordUiState.() -> ForgotPasswordUiState) {
        if (state.value.isSubmitting || state.value.step == RecoveryStep.SUCCESS) return
        mutableState.update { it.change().copy(failure = null) }
    }

    private fun start(call: suspend () -> Unit) {
        mutableState.update {
            it.copy(isSubmitting = true, errors = emptyMap(), codeError = null, failure = null)
        }
        request = viewModelScope.launch { call() }
    }

    private companion object {
        const val EMAIL = "recovery_email"
        const val CODE_REQUESTED = "recovery_code_requested"
    }
}
