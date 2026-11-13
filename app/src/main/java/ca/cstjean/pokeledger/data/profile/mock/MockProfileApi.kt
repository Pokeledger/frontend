package ca.cstjean.pokeledger.data.profile.mock

import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.common.mock.MockAccount
import ca.cstjean.pokeledger.data.common.mock.MockIdentity
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockState
import ca.cstjean.pokeledger.data.profile.remote.ProfileApi
import ca.cstjean.pokeledger.data.profile.remote.ProfileDto
import ca.cstjean.pokeledger.data.profile.remote.UpdateProfileDto
import java.io.IOException
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

class MockProfileApi(
    private val json: Json,
    private val server: MockServer,
    private val latencyMillis: Long
) : ProfileApi {
    @Inject
    constructor(json: Json, server: MockServer) : this(json, server, DEFAULT_LATENCY_MILLIS)

    override suspend fun profile(): Response<ProfileDto> = answer(update = null)

    override suspend fun updateProfile(body: UpdateProfileDto): Response<ProfileDto> =
        answer(update = body)

    private suspend fun answer(update: UpdateProfileDto?): Response<ProfileDto> {
        delay(latencyMillis)
        val identity = server.currentIdentity()
        return server.transaction { state ->
            when (identity) {
                is MockIdentity.Simulated -> state.sessions[identity.token]
                    ?.let { id -> state.accounts.firstOrNull { it.id == id } }
                    ?.let { account -> simulated(state, account, update) }
                    ?: error(UNAUTHORIZED)

                is MockIdentity.Remote -> remote(state, identity, update)

                null -> error(UNAUTHORIZED)
            }
        }
    }

    private fun simulated(
        state: MockState,
        account: MockAccount,
        update: UpdateProfileDto?
    ): Response<ProfileDto> = when {
        account.email == MockProfileScenarios.OFFLINE_EMAIL -> throw IOException(
            "Simulated failure"
        )

        account.email == MockProfileScenarios.SERVER_ERROR_EMAIL -> error(INTERNAL_ERROR)

        update == null -> Response.success(HTTP_OK, account.toProfile())

        account.email == MockProfileScenarios.REFUSED_EMAIL -> error(PROFILE_REFUSED)

        else -> {
            val updated = account.copy(displayName = update.displayName, bio = update.bio)
            state.accounts[state.accounts.indexOf(account)] = updated
            Response.success(HTTP_OK, updated.toProfile())
        }
    }

    // Real Auth: the account lives on the real server. Only its username is known (from the session),
    // and the editable fields are kept in the mock data of that account.
    private fun remote(
        state: MockState,
        identity: MockIdentity.Remote,
        update: UpdateProfileDto?
    ): Response<ProfileDto> {
        val key = "remote:${identity.userId}"
        val data = state.dataOf(key).let { current ->
            update?.let { current.copy(displayName = it.displayName, bio = it.bio) }
                ?.also { state.users[key] = it }
                ?: current
        }
        return Response.success(
            HTTP_OK,
            ProfileDto(
                email = null,
                username = identity.username.orEmpty(),
                displayName = data.displayName,
                bio = data.bio
            )
        )
    }

    private fun MockAccount.toProfile() = ProfileDto(
        email = email,
        username = username,
        displayName = displayName,
        bio = bio
    )

    private fun <T> error(body: ApiErrorDto): Response<T> = Response.error(
        body.statusCode,
        json.encodeToString(body).toResponseBody("application/json".toMediaType())
    )

    private companion object {
        val INTERNAL_ERROR =
            ApiErrorDto(HTTP_INTERNAL_ERROR, "INTERNAL_ERROR", "Internal server error.")
        val PROFILE_REFUSED =
            ApiErrorDto(400, "VALIDATION_FAILED", "Profile fields were refused.")
        val UNAUTHORIZED = ApiErrorDto(HTTP_UNAUTHORIZED, "UNAUTHORIZED", "Unauthorized.")
        const val DEFAULT_LATENCY_MILLIS = 800L
    }
}
