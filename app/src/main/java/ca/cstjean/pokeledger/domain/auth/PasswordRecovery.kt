package ca.cstjean.pokeledger.domain.auth

data class PasswordResetForm(val email: String, val code: String, val password: String) {
    override fun toString() =
        "PasswordResetForm(email=$email, code=${Secrets.MASK}, password=${Secrets.MASK})"
}

sealed interface RecoveryResult {
    data object Success : RecoveryResult
    data object InvalidCode : RecoveryResult
    data object ExpiredCode : RecoveryResult
    data object Rejected : RecoveryResult
    data class InvalidPassword(val error: FieldError) : RecoveryResult

    /** Auth refused the code field itself (`REQUIRED`, `INVALID_FORMAT`) before checking it. */
    data class InvalidCodeField(val error: FieldError) : RecoveryResult
    data object TooManyRequests : RecoveryResult
    data object NetworkError : RecoveryResult
    data object ServerError : RecoveryResult
}

interface PasswordRecoveryRepository {
    /** Success is neutral: it does not confirm whether the email belongs to an account. */
    suspend fun requestCode(email: String): RecoveryResult

    suspend fun resetPassword(form: PasswordResetForm): RecoveryResult
}

object RecoveryRules {
    private val codePattern = Regex("^[0-9]{6}$")

    fun codeError(code: String): FieldError? = when {
        code.isEmpty() -> FieldError.REQUIRED
        !codePattern.matches(code) -> FieldError.INVALID_FORMAT
        else -> null
    }
}
