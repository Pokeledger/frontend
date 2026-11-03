package ca.cstjean.pokeledger.data.auth.mock

import ca.cstjean.pokeledger.data.auth.remote.AccountDto
import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.auth.remote.ApiFieldErrorDto
import ca.cstjean.pokeledger.data.auth.remote.AuthApi
import ca.cstjean.pokeledger.data.auth.remote.LoginRequestDto
import ca.cstjean.pokeledger.data.auth.remote.LoginResponseDto
import ca.cstjean.pokeledger.data.auth.remote.RefreshResponseDto
import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import ca.cstjean.pokeledger.data.auth.remote.SessionUserDto
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_CREATED
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/**
 * Simulated Auth service, enabled by `pokeledger.mock.auth=true` (debug builds only).
 * It answers with the DTOs of docs/api/auth.md, so the real API is a drop-in replacement.
 * Scenarios are chosen with the values in [MockAuthScenarios]. Accounts and sessions live in memory:
 * an account created by sign-up can sign in until the process ends. Delete this package once the
 * real service is deployed.
 */
class MockAuthApi(private val json: Json, private val latencyMillis: Long) : AuthApi {

    @Inject
    constructor(json: Json) : this(json, DEFAULT_LATENCY_MILLIS)

    private class Account(
        val id: String,
        val email: String,
        val username: String,
        val password: String,
        val role: String
    ) {
        fun matches(identifier: String) = email == identifier || username.lowercase() == identifier
    }

    private val accounts = mutableListOf(
        Account(
            newId(),
            MockAuthScenarios.USER_EMAIL,
            MockAuthScenarios.USER_USERNAME,
            MockAuthScenarios.USER_PASSWORD,
            "user"
        ),
        Account(
            newId(),
            MockAuthScenarios.ADMIN_EMAIL,
            MockAuthScenarios.ADMIN_USERNAME,
            MockAuthScenarios.ADMIN_PASSWORD,
            "admin"
        ),
        Account(
            newId(),
            MockAuthScenarios.EXPIRING_EMAIL,
            "Expire",
            MockAuthScenarios.USER_PASSWORD,
            "user"
        )
    )

    // Tokens the "server" accepts. Sign-out removes one; the expiring account never gets one.
    private val sessions = mutableSetOf<String>()

    override suspend fun register(body: RegisterRequestDto): Response<AccountDto> {
        delay(latencyMillis)
        val email = body.email.lowercase()
        val username = body.username.lowercase()
        val taken = buildList {
            if (email == MockAuthScenarios.TAKEN_EMAIL) add(alreadyUsed("email"))
            if (username == MockAuthScenarios.TAKEN_USERNAME) add(alreadyUsed("username"))
        }
        return when {
            email == MockAuthScenarios.NETWORK_ERROR_EMAIL -> throw IOException("Simulated failure")

            email == MockAuthScenarios.SERVER_ERROR_EMAIL ->
                error(INTERNAL_ERROR)

            email == MockAuthScenarios.TOO_MANY_REQUESTS_EMAIL ->
                error(TOO_MANY_REQUESTS)

            email == MockAuthScenarios.EMPTY_RESPONSE_EMAIL ->
                Response.success<AccountDto>(HTTP_CREATED, null)

            taken.isNotEmpty() ->
                error(
                    ApiErrorDto(
                        HTTP_CONFLICT,
                        "ACCOUNT_CONFLICT",
                        "Email or username already used.",
                        taken
                    )
                )

            else -> {
                val account = Account(newId(), email, body.username, body.password, "user")
                synchronized(accounts) { accounts += account }
                Response.success(
                    HTTP_CREATED,
                    AccountDto(account.id, email, body.username, createdAt = CREATED_AT)
                )
            }
        }
    }

    override suspend fun login(body: LoginRequestDto): Response<LoginResponseDto> {
        delay(latencyMillis)
        val identifier = body.identifier.lowercase()
        return when (identifier) {
            MockAuthScenarios.NETWORK_ERROR_EMAIL -> throw IOException("Simulated failure")

            MockAuthScenarios.SERVER_ERROR_EMAIL -> error(INTERNAL_ERROR)

            MockAuthScenarios.TOO_MANY_REQUESTS_EMAIL -> error(TOO_MANY_REQUESTS)

            MockAuthScenarios.EMPTY_RESPONSE_EMAIL -> Response.success<LoginResponseDto>(
                HTTP_OK,
                null
            )

            else -> {
                val account =
                    synchronized(accounts) { accounts.firstOrNull { it.matches(identifier) } }
                if (account == null || account.password != body.password) {
                    error(INVALID_CREDENTIALS)
                } else {
                    Response.success(HTTP_OK, sessionOf(account))
                }
            }
        }
    }

    override suspend fun refresh(bearer: String): Response<RefreshResponseDto> {
        delay(latencyMillis)
        return if (isOpen(bearer)) {
            Response.success(HTTP_OK, RefreshResponseDto(EXPIRES_AT))
        } else {
            unauthorized()
        }
    }

    override suspend fun logout(bearer: String): Response<Unit> {
        delay(latencyMillis)
        synchronized(sessions) { sessions -= bearer.removePrefix(BEARER_PREFIX) }
        return Response.success(HTTP_NO_CONTENT, Unit)
    }

    private fun sessionOf(account: Account): LoginResponseDto {
        val token = "mock-${UUID.randomUUID()}"
        if (account.email != MockAuthScenarios.EXPIRING_EMAIL) {
            synchronized(sessions) { sessions += token }
        }
        return LoginResponseDto(
            token = token,
            expiresAt = EXPIRES_AT,
            user = SessionUserDto(account.id, account.username, account.role)
        )
    }

    private fun isOpen(bearer: String) =
        synchronized(sessions) { bearer.removePrefix(BEARER_PREFIX) in sessions }

    private fun newId() = UUID.randomUUID().toString()

    private fun alreadyUsed(field: String) = ApiFieldErrorDto(field, "ALREADY_USED")

    private fun unauthorized(): Response<RefreshResponseDto> = error(UNAUTHORIZED)

    private fun <T> error(body: ApiErrorDto): Response<T> = Response.error(
        body.statusCode,
        json.encodeToString(body).toResponseBody("application/json".toMediaType())
    )

    private companion object {
        val INTERNAL_ERROR =
            ApiErrorDto(HTTP_INTERNAL_ERROR, "INTERNAL_ERROR", "Internal server error.")
        val TOO_MANY_REQUESTS = ApiErrorDto(429, "TOO_MANY_REQUESTS", "Too many tries.")
        val INVALID_CREDENTIALS =
            ApiErrorDto(HTTP_UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid credentials.")
        val UNAUTHORIZED = ApiErrorDto(HTTP_UNAUTHORIZED, "UNAUTHORIZED", "Unauthorized.")
        const val DEFAULT_LATENCY_MILLIS = 800L
        const val BEARER_PREFIX = "Bearer "
        const val CREATED_AT = "2026-11-01T12:00:00.000Z"
        const val EXPIRES_AT = "2027-01-30T12:00:00.000Z"
    }
}
