package ca.cstjean.pokeledger.data.auth

import android.util.Log
import ca.cstjean.pokeledger.data.auth.remote.AccountDto
import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.auth.remote.AuthApi
import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import ca.cstjean.pokeledger.domain.auth.Account
import ca.cstjean.pokeledger.domain.auth.AuthRepository
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.RegisterResult
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.domain.auth.RegistrationForm
import java.io.IOException
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_CONFLICT
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.Response

/** Maps the Auth service contract to domain results. Works the same with the real and the simulated API. */
class AuthRepositoryImpl @Inject constructor(private val api: AuthApi, private val json: Json) :
    AuthRepository {

    override suspend fun register(form: RegistrationForm): RegisterResult {
        val request = RegisterRequestDto(
            email = form.email.trim(),
            username = form.username.trim(),
            password = form.password
        )
        return try {
            api.register(request).toResult()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: IOException) {
            RegisterResult.NetworkError
        } catch (_: SerializationException) {
            RegisterResult.ServerError
        } catch (@Suppress("TooGenericExceptionCaught") failure: RuntimeException) {
            // Any other failure of the HTTP stack is shown as a server error instead of crashing.
            // Only its type is logged, so a wiring error stays visible: the message or the stack
            // trace could quote the request, which holds the password.
            Log.e(TAG, "Unexpected sign-up failure: ${failure.javaClass.name}")
            RegisterResult.ServerError
        }
    }

    private fun Response<AccountDto>.toResult(): RegisterResult {
        val body = body()
        return when {
            isSuccessful && body != null -> RegisterResult.Success(body.toAccount())
            code() == HTTP_BAD_REQUEST || code() == HTTP_CONFLICT -> rejection()
            code() == HTTP_TOO_MANY_REQUESTS -> RegisterResult.TooManyRequests
            else -> RegisterResult.ServerError
        }
    }

    // Retrofit always sets the error body of an unsuccessful response; an empty one fails to decode.
    private fun Response<AccountDto>.rejection(): RegisterResult {
        val error = json.decodeFromString<ApiErrorDto>(errorBody()?.string().orEmpty())
        // Like the local validation, keep the first error of each field.
        val fieldErrors = buildMap {
            error.errors.forEach { fieldError ->
                val field = fieldOf(fieldError.field) ?: return@forEach
                if (field !in this) put(field, errorOf(fieldError.code))
            }
        }
        return if (fieldErrors.isEmpty()) {
            RegisterResult.ServerError
        } else {
            RegisterResult.Rejected(fieldErrors)
        }
    }

    private fun fieldOf(name: String): RegistrationField? = when (name) {
        "email" -> RegistrationField.EMAIL
        "username" -> RegistrationField.USERNAME
        "password" -> RegistrationField.PASSWORD
        else -> null
    }

    // MISMATCH only exists in the form; any code the app does not know becomes UNKNOWN.
    private fun errorOf(code: String): FieldError =
        FieldError.entries.firstOrNull { it.name == code && it != FieldError.MISMATCH }
            ?: FieldError.UNKNOWN

    private fun AccountDto.toAccount() = Account(id = id, email = email, username = username)

    private companion object {
        const val TAG = "AuthRepository"

        // Missing from java.net.HttpURLConnection.
        const val HTTP_TOO_MANY_REQUESTS = 429
    }
}
