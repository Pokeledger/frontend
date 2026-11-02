package ca.cstjean.pokeledger.data.auth.mock

import ca.cstjean.pokeledger.data.auth.remote.AccountDto
import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.auth.remote.ApiFieldErrorDto
import ca.cstjean.pokeledger.data.auth.remote.AuthApi
import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_CREATED
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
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
 * Scenarios are chosen with the values in [MockAuthScenarios]. Delete this package once the real
 * service is deployed.
 */
class MockAuthApi(private val json: Json, private val latencyMillis: Long) : AuthApi {

    @Inject
    constructor(json: Json) : this(json, DEFAULT_LATENCY_MILLIS)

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
                error(ApiErrorDto(HTTP_INTERNAL_ERROR, "INTERNAL_ERROR", "Internal server error."))

            email == MockAuthScenarios.TOO_MANY_REQUESTS_EMAIL ->
                error(ApiErrorDto(HTTP_TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", "Too many tries."))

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

            else -> Response.success(
                HTTP_CREATED,
                AccountDto(
                    id = UUID.randomUUID().toString(),
                    email = email,
                    username = body.username,
                    createdAt = CREATED_AT
                )
            )
        }
    }

    private fun alreadyUsed(field: String) = ApiFieldErrorDto(field, "ALREADY_USED")

    private fun error(body: ApiErrorDto): Response<AccountDto> = Response.error(
        body.statusCode,
        json.encodeToString(body).toResponseBody("application/json".toMediaType())
    )

    private companion object {
        const val DEFAULT_LATENCY_MILLIS = 800L
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val CREATED_AT = "2026-11-01T12:00:00.000Z"
    }
}
