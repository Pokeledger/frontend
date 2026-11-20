package ca.cstjean.pokeledger.data.auth

import android.util.Log
import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.auth.remote.PasswordRecoveryApi
import ca.cstjean.pokeledger.data.auth.remote.PasswordResetRequestDto
import ca.cstjean.pokeledger.data.auth.remote.RecoveryRequestDto
import ca.cstjean.pokeledger.domain.auth.PasswordRecoveryRepository
import ca.cstjean.pokeledger.domain.auth.PasswordResetForm
import ca.cstjean.pokeledger.domain.auth.RecoveryResult
import java.io.IOException
import java.net.HttpURLConnection.HTTP_ACCEPTED
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.Response

class PasswordRecoveryRepositoryImpl @Inject constructor(
    private val api: PasswordRecoveryApi,
    private val json: Json
) : PasswordRecoveryRepository {
    override suspend fun requestCode(email: String): RecoveryResult = guarded {
        val response = api.requestCode(RecoveryRequestDto(email.trim().lowercase()))
        when (response.code()) {
            HTTP_ACCEPTED -> RecoveryResult.Success

            // Auth only refuses the email field (missing or too long); its answer stays neutral.
            HTTP_BAD_REQUEST -> RecoveryResult.Rejected

            HTTP_TOO_MANY_REQUESTS -> RecoveryResult.TooManyRequests

            else -> RecoveryResult.ServerError
        }
    }

    override suspend fun resetPassword(form: PasswordResetForm): RecoveryResult = guarded {
        val response = api.resetPassword(
            PasswordResetRequestDto(form.email.trim().lowercase(), form.code.trim(), form.password)
        )
        when (response.code()) {
            HTTP_NO_CONTENT -> RecoveryResult.Success
            HTTP_BAD_REQUEST, HTTP_GONE -> response.rejection()
            HTTP_TOO_MANY_REQUESTS -> RecoveryResult.TooManyRequests
            else -> RecoveryResult.ServerError
        }
    }

    private fun Response<Unit>.rejection(): RecoveryResult {
        val error = json.decodeFromString<ApiErrorDto>(errorBody()?.string().orEmpty())
        return when {
            code() == HTTP_GONE && error.code == "EXPIRED_CODE" -> RecoveryResult.ExpiredCode

            code() == HTTP_BAD_REQUEST && error.code == "INVALID_CODE" -> RecoveryResult.InvalidCode

            code() == HTTP_BAD_REQUEST && error.code == VALIDATION_FAILED -> {
                val password = error.errors.firstOrNull { it.field == "password" }
                val code = error.errors.firstOrNull { it.field == "code" }
                when {
                    password != null -> RecoveryResult.InvalidPassword(fieldErrorOf(password.code))
                    code != null -> RecoveryResult.InvalidCodeField(fieldErrorOf(code.code))
                    else -> RecoveryResult.Rejected
                }
            }

            else -> RecoveryResult.ServerError
        }
    }

    private suspend fun guarded(call: suspend () -> RecoveryResult): RecoveryResult = try {
        call()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: IOException) {
        RecoveryResult.NetworkError
    } catch (_: SerializationException) {
        RecoveryResult.ServerError
    } catch (@Suppress("TooGenericExceptionCaught") failure: RuntimeException) {
        Log.e(TAG, "Unexpected recovery failure: ${failure.javaClass.name}")
        RecoveryResult.ServerError
    }

    private companion object {
        const val TAG = "PasswordRecovery"
        const val HTTP_TOO_MANY_REQUESTS = 429

        /** Shared by Auth and Core for a refused field (Auth's error-catalogue.ts). */
        const val VALIDATION_FAILED = "VALIDATION_FAILED"
    }
}
