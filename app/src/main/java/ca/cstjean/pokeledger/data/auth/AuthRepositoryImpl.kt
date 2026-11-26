package ca.cstjean.pokeledger.data.auth

import android.util.Log
import ca.cstjean.pokeledger.data.auth.remote.AccountDto
import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.auth.remote.AuthApi
import ca.cstjean.pokeledger.data.auth.remote.DeleteAccountRequestDto
import ca.cstjean.pokeledger.data.auth.remote.LoginRequestDto
import ca.cstjean.pokeledger.data.auth.remote.LoginResponseDto
import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import ca.cstjean.pokeledger.domain.auth.Account
import ca.cstjean.pokeledger.domain.auth.AuthRepository
import ca.cstjean.pokeledger.domain.auth.DeleteAccountResult
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.LoginForm
import ca.cstjean.pokeledger.domain.auth.LoginResult
import ca.cstjean.pokeledger.domain.auth.RefreshResult
import ca.cstjean.pokeledger.domain.auth.RegisterResult
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.domain.auth.RegistrationForm
import ca.cstjean.pokeledger.domain.auth.Session
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.auth.UserRole
import java.io.IOException
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.Response

/** Maps the Auth service contract to domain results. */
@Suppress("TooManyFunctions") // One function per Auth route, plus the shared error handling.
class AuthRepositoryImpl @Inject constructor(private val api: AuthApi, private val json: Json) :
    AuthRepository {

    override suspend fun register(form: RegistrationForm): RegisterResult {
        val request = RegisterRequestDto(
            email = form.email.trim(),
            username = form.username.trim(),
            password = form.password
        )
        return guarded("sign-up", RegisterResult.NetworkError, RegisterResult.ServerError) {
            api.register(request).toResult()
        }
    }

    override suspend fun login(form: LoginForm): LoginResult {
        val request = LoginRequestDto(identifier = form.identifier.trim(), password = form.password)
        return guarded("sign-in", LoginResult.NetworkError, LoginResult.ServerError) {
            api.login(request).toLoginResult()
        }
    }

    override suspend fun refresh(token: String): RefreshResult =
        guarded("renewal", RefreshResult.Unavailable, RefreshResult.Unavailable) {
            val response = api.refresh("Bearer $token")
            val body = response.body()
            when {
                response.isSuccessful && body != null -> RefreshResult.Renewed(body.expiresAt)
                response.code() == HTTP_UNAUTHORIZED -> RefreshResult.SessionLost
                else -> RefreshResult.Unavailable
            }
        }

    override suspend fun logout(token: String) {
        guarded("sign-out", Unit, Unit) { api.logout("Bearer $token") }
    }

    override suspend fun deleteAccount(token: String, password: String): DeleteAccountResult =
        guarded(
            "account deletion",
            DeleteAccountResult.NetworkError,
            DeleteAccountResult.ServerError
        ) {
            val response = api.deleteAccount("Bearer $token", DeleteAccountRequestDto(password))
            when {
                response.isSuccessful -> DeleteAccountResult.Deleted

                // The two 401 differ by their code: only UNAUTHORIZED means a lost session.
                response.code() == HTTP_UNAUTHORIZED -> when (json.errorCodeOf(response)) {
                    INVALID_CREDENTIALS -> DeleteAccountResult.WrongPassword
                    else -> DeleteAccountResult.SessionLost
                }

                response.code() == HTTP_TOO_MANY_REQUESTS -> DeleteAccountResult.TooManyRequests

                else -> DeleteAccountResult.ServerError
            }
        }

    /**
     * Runs one call and turns every failure into [onNetwork] or [onServer], so no exception reaches
     * the UI. Only the type of an unexpected failure is logged, so a wiring error stays visible: its
     * message or stack trace could quote the request, which holds the password or the token.
     */
    private suspend inline fun <T> guarded(
        operation: String,
        onNetwork: T,
        onServer: T,
        call: () -> T
    ): T = try {
        call()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: IOException) {
        onNetwork
    } catch (_: SerializationException) {
        onServer
    } catch (@Suppress("TooGenericExceptionCaught") failure: RuntimeException) {
        // Any other failure of the HTTP stack is shown as a server error instead of crashing.
        Log.e(TAG, "Unexpected $operation failure: ${failure.javaClass.name}")
        onServer
    }

    private fun Response<LoginResponseDto>.toLoginResult(): LoginResult {
        val body = body()
        // On the login route a 401 is a refused form, never a lost session.
        return when {
            isSuccessful && body != null -> LoginResult.Success(body.toSession())
            code() == HTTP_UNAUTHORIZED -> LoginResult.InvalidCredentials
            code() == HTTP_TOO_MANY_REQUESTS -> LoginResult.TooManyRequests
            else -> LoginResult.ServerError
        }
    }

    private fun LoginResponseDto.toSession() = Session(
        token = token,
        expiresAt = expiresAt,
        user = SessionUser(user.id, user.username, UserRole.fromContract(user.role))
    )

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
                val field = registrationFieldOf(fieldError.field) ?: return@forEach
                if (field !in this) put(field, fieldErrorOf(fieldError.code))
            }
        }
        return if (fieldErrors.isEmpty()) {
            RegisterResult.ServerError
        } else {
            RegisterResult.Rejected(fieldErrors)
        }
    }

    private fun AccountDto.toAccount() = Account(id = id, email = email, username = username)

    private companion object {
        const val TAG = "AuthRepository"
        const val INVALID_CREDENTIALS = "INVALID_CREDENTIALS"

        // Missing from java.net.HttpURLConnection.
        const val HTTP_TOO_MANY_REQUESTS = 429
    }
}

/** The `code` of an error answer, or null when it cannot be read. */
private fun Json.errorCodeOf(response: Response<*>): String? = runCatching {
    decodeFromString<ApiErrorDto>(response.errorBody()?.string().orEmpty()).code
}.getOrNull()
