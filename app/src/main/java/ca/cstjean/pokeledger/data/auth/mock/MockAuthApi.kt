package ca.cstjean.pokeledger.data.auth.mock

import ca.cstjean.pokeledger.data.auth.remote.AccountDto
import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.auth.remote.ApiFieldErrorDto
import ca.cstjean.pokeledger.data.auth.remote.AuthApi
import ca.cstjean.pokeledger.data.auth.remote.DeleteAccountRequestDto
import ca.cstjean.pokeledger.data.auth.remote.LoginRequestDto
import ca.cstjean.pokeledger.data.auth.remote.LoginResponseDto
import ca.cstjean.pokeledger.data.auth.remote.RefreshResponseDto
import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import ca.cstjean.pokeledger.data.auth.remote.SessionUserDto
import ca.cstjean.pokeledger.data.common.mock.MockAccount
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.MockServer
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
 * Simulated Auth service, enabled by `pokeledger.mock.auth=true`.
 * It answers with the DTOs of docs/api/auth.md, so the real API is a drop-in replacement.
 * Scenarios are chosen with the values in [MockAuthScenarios]. Accounts and sessions are kept by
 * [MockServer], like a real server: an account created by sign-up can sign in after a restart, and a
 * saved session is still accepted at the next renewal.
 */
class MockAuthApi(
    private val json: Json,
    private val server: MockServer,
    private val latencyMillis: Long
) : AuthApi {

    @Inject
    constructor(json: Json, server: MockServer) : this(json, server, DEFAULT_LATENCY_MILLIS)

    override suspend fun register(body: RegisterRequestDto): Response<AccountDto> {
        delay(latencyMillis)
        val email = body.email.trim().lowercase()
        val username = body.username.trim()
        return when (email) {
            MockAuthScenarios.NETWORK_ERROR_EMAIL -> throw IOException("Simulated failure")

            MockAuthScenarios.SERVER_ERROR_EMAIL -> error(INTERNAL_ERROR)

            MockAuthScenarios.TOO_MANY_REQUESTS_EMAIL -> error(TOO_MANY_REQUESTS)

            MockAuthScenarios.EMPTY_RESPONSE_EMAIL ->
                Response.success<AccountDto>(HTTP_CREATED, null)

            else -> server.transaction { state ->
                val taken = buildList {
                    val lower = username.lowercase()
                    if (email == MockAuthScenarios.TAKEN_EMAIL ||
                        state.accounts.any { it.email == email }
                    ) {
                        add(alreadyUsed("email"))
                    }
                    if (lower == MockAuthScenarios.TAKEN_USERNAME ||
                        state.accounts.any { it.username.lowercase() == lower }
                    ) {
                        add(alreadyUsed("username"))
                    }
                }
                if (taken.isNotEmpty()) {
                    error(
                        ApiErrorDto(
                            HTTP_CONFLICT,
                            "ACCOUNT_CONFLICT",
                            "Email or username already used.",
                            taken
                        )
                    )
                } else {
                    val id = UUID.randomUUID().toString()
                    state.accounts += MockSeed.account(id, email, username, body.password, "user")
                    Response.success(
                        HTTP_CREATED,
                        AccountDto(id, email, username, createdAt = CREATED_AT)
                    )
                }
            }
        }
    }

    override suspend fun login(body: LoginRequestDto): Response<LoginResponseDto> {
        delay(latencyMillis)
        val identifier = body.identifier.trim().lowercase()
        return when (identifier) {
            MockAuthScenarios.NETWORK_ERROR_EMAIL -> throw IOException("Simulated failure")

            MockAuthScenarios.SERVER_ERROR_EMAIL -> error(INTERNAL_ERROR)

            MockAuthScenarios.TOO_MANY_REQUESTS_EMAIL -> error(TOO_MANY_REQUESTS)

            MockAuthScenarios.EMPTY_RESPONSE_EMAIL -> Response.success<LoginResponseDto>(
                HTTP_OK,
                null
            )

            else -> server.transaction { state ->
                val account = state.accounts.firstOrNull { it.matches(identifier) }
                if (account == null || !account.checks(body.password)) {
                    error(INVALID_CREDENTIALS)
                } else {
                    val token = "mock-${UUID.randomUUID()}"
                    // The expiring account never gets a session the server keeps.
                    if (account.email != MockAuthScenarios.EXPIRING_EMAIL) {
                        state.sessions[token] = account.id
                    }
                    Response.success(HTTP_OK, sessionOf(account, token))
                }
            }
        }
    }

    override suspend fun refresh(bearer: String): Response<RefreshResponseDto> {
        delay(latencyMillis)
        val open = server.transaction { bearer.removePrefix(BEARER_PREFIX) in it.sessions }
        return if (open) {
            Response.success(
                HTTP_OK,
                RefreshResponseDto(EXPIRES_AT)
            )
        } else {
            unauthorized()
        }
    }

    override suspend fun logout(bearer: String): Response<Unit> {
        delay(latencyMillis)
        server.transaction { it.sessions.remove(bearer.removePrefix(BEARER_PREFIX)) }
        return Response.success(HTTP_NO_CONTENT, Unit)
    }

    override suspend fun deleteAccount(
        bearer: String,
        body: DeleteAccountRequestDto
    ): Response<Unit> {
        delay(latencyMillis)
        return server.transaction { state ->
            val token = bearer.removePrefix(BEARER_PREFIX)
            val account = state.sessions[token]?.let { id ->
                state.accounts.firstOrNull {
                    it.id ==
                        id
                }
            }
            when {
                account == null -> error(UNAUTHORIZED)

                !account.checks(body.password) -> error(INVALID_CREDENTIALS)

                else -> {
                    // Auth's part: the account and every one of its sessions.
                    state.accounts.removeAll { it.id == account.id }
                    state.sessions.values.removeAll { it == account.id }
                    Response.success(HTTP_NO_CONTENT, Unit)
                }
            }
        }
    }

    private fun sessionOf(account: MockAccount, token: String) = LoginResponseDto(
        token = token,
        expiresAt = EXPIRES_AT,
        user = SessionUserDto(account.id, account.username, account.role)
    )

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
