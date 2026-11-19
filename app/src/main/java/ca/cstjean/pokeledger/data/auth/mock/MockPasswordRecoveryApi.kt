package ca.cstjean.pokeledger.data.auth.mock

import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.auth.remote.ApiFieldErrorDto
import ca.cstjean.pokeledger.data.auth.remote.PasswordRecoveryApi
import ca.cstjean.pokeledger.data.auth.remote.PasswordResetRequestDto
import ca.cstjean.pokeledger.data.auth.remote.RecoveryRequestDto
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockState
import ca.cstjean.pokeledger.data.common.mock.StoredRecovery
import ca.cstjean.pokeledger.domain.auth.RecoveryRules
import ca.cstjean.pokeledger.domain.auth.RegistrationRules
import java.io.IOException
import java.net.HttpURLConnection.HTTP_ACCEPTED
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/** Debug-only service selection, sharing the accounts and sessions of MockAuthApi. */
class MockPasswordRecoveryApi(
    private val json: Json,
    private val server: MockServer,
    private val latencyMillis: Long,
    private val now: () -> Long = System::currentTimeMillis
) : PasswordRecoveryApi {
    @Inject
    constructor(json: Json, server: MockServer) : this(json, server, LATENCY_MILLIS)

    override suspend fun requestCode(body: RecoveryRequestDto): Response<Unit> {
        delay(latencyMillis)
        val email = body.email.trim().lowercase()
        val emailErrors = emailErrors(email)
        return scenario(email) ?: if (emailErrors.isNotEmpty()) {
            validationFailed(emailErrors)
        } else {
            server.transaction { state ->
                val previous = state.recoveries[email]
                val timestamp = now()
                if (previous != null && timestamp - previous.requestedAt < RESEND_MILLIS) {
                    error(HTTP_TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS")
                } else {
                    // Identical state and response for existing and unknown accounts.
                    state.recoveries[email] =
                        StoredRecovery(MockServer.hash(email, DEMO_CODE), timestamp)
                    Response.success(HTTP_ACCEPTED, Unit)
                }
            }
        }
    }

    override suspend fun resetPassword(body: PasswordResetRequestDto): Response<Unit> {
        delay(latencyMillis)
        val email = body.email.trim().lowercase()
        val fieldErrors = resetErrors(email, body)
        return scenario(email) ?: if (fieldErrors.isNotEmpty()) {
            validationFailed(fieldErrors)
        } else {
            server.transaction { state -> reset(state, email, body) }
        }
    }

    // Same checks and order as Auth's recovery.validation.ts: only the shape of the email (an
    // unknown or malformed address gets the neutral answer), the code format and a password.
    private fun emailErrors(email: String): List<ApiFieldErrorDto> = when {
        email.isEmpty() -> listOf(ApiFieldErrorDto("email", "REQUIRED"))
        email.length > EMAIL_MAX -> listOf(ApiFieldErrorDto("email", "TOO_LONG"))
        else -> emptyList()
    }

    private fun resetErrors(email: String, body: PasswordResetRequestDto) = buildList {
        addAll(emailErrors(email))
        RecoveryRules.codeError(body.code.trim())?.let { add(ApiFieldErrorDto("code", it.name)) }
        if (body.password.isEmpty()) add(ApiFieldErrorDto("password", "REQUIRED"))
    }

    private fun validationFailed(fields: List<ApiFieldErrorDto>): Response<Unit> =
        error(HTTP_BAD_REQUEST, "VALIDATION_FAILED", fields)

    private fun reset(
        state: MockState,
        email: String,
        body: PasswordResetRequestDto
    ): Response<Unit> {
        val recovery = state.recoveries[email]
        val index = state.accounts.indexOfFirst { it.email == email }
        return when {
            recovery == null -> error(HTTP_BAD_REQUEST, "INVALID_CODE")

            now() - recovery.requestedAt >= EXPIRY_MILLIS || body.code == EXPIRED_DEMO_CODE ->
                error(HTTP_GONE, "EXPIRED_CODE")

            recovery.attempts >= MAX_ATTEMPTS -> error(HTTP_TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS")

            recovery.codeHash != MockServer.hash(email, body.code) || index < 0 -> {
                state.recoveries[email] = recovery.copy(attempts = recovery.attempts + 1)
                error(HTTP_BAD_REQUEST, "INVALID_CODE")
            }

            else -> changePassword(state, index, body)
        }
    }

    private fun changePassword(
        state: MockState,
        index: Int,
        body: PasswordResetRequestDto
    ): Response<Unit> {
        val passwordError = RegistrationRules.passwordError(body.password)
        if (passwordError != null) {
            return validationFailed(listOf(ApiFieldErrorDto("password", passwordError.name)))
        }
        val account = state.accounts[index]
        state.accounts[index] =
            account.copy(passwordHash = MockServer.hash(account.id, body.password))
        state.sessions.entries.removeAll { it.value == account.id }
        state.recoveries.remove(account.email)
        return Response.success(HTTP_NO_CONTENT, Unit)
    }

    private fun scenario(email: String): Response<Unit>? = when (email) {
        MockAuthScenarios.NETWORK_ERROR_EMAIL -> throw IOException("Simulated failure")

        MockAuthScenarios.SERVER_ERROR_EMAIL -> error(HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")

        MockAuthScenarios.TOO_MANY_REQUESTS_EMAIL -> error(
            HTTP_TOO_MANY_REQUESTS,
            "TOO_MANY_REQUESTS"
        )

        else -> null
    }

    private fun error(
        status: Int,
        code: String,
        fields: List<ApiFieldErrorDto> = emptyList()
    ): Response<Unit> = Response.error(
        status,
        json.encodeToString(ApiErrorDto(status, code, errors = fields))
            .toResponseBody("application/json".toMediaType())
    )

    private companion object {
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val LATENCY_MILLIS = 800L
        const val EMAIL_MAX = 254
        const val RESEND_MILLIS = 60_000L
        const val EXPIRY_MILLIS = 900_000L
        const val MAX_ATTEMPTS = 5
        const val DEMO_CODE = "123456"
        const val EXPIRED_DEMO_CODE = "000000"
    }
}
