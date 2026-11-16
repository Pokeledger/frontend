package ca.cstjean.pokeledger.data.profile.mock

import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockState
import ca.cstjean.pokeledger.data.common.mock.StoredProfile
import ca.cstjean.pokeledger.data.common.mock.socialIdentity
import ca.cstjean.pokeledger.data.profile.remote.OwnProfileDto
import ca.cstjean.pokeledger.data.profile.remote.ProfileApi
import ca.cstjean.pokeledger.data.profile.remote.PublicProfileDto
import ca.cstjean.pokeledger.data.profile.remote.UpdateProfileDto
import ca.cstjean.pokeledger.domain.profile.ProfileRules
import java.io.IOException
import java.net.HttpURLConnection.HTTP_OK
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Simulated profile routes of Core (N3.1–N3.2, docs/api/profile-contract.md), on the shared [MockServer]. Works with
 * simulated or real Auth: the profile is created private for the signed-in account on its first read.
 */
class MockProfileApi(json: Json, private val server: MockServer, private val latencyMillis: Long) :
    ProfileApi {
    @Inject
    constructor(json: Json, server: MockServer) : this(json, server, DEFAULT_LATENCY_MILLIS)

    private val responses = MockResponses(json)

    override suspend fun me(): Response<OwnProfileDto> = answer { _, me ->
        Response.success(HTTP_OK, me.toOwn())
    }

    override suspend fun updateMe(body: UpdateProfileDto): Response<OwnProfileDto> = answer {
            state,
            me
        ->
        val message = body.contactMessage
        when {
            scenario(me.id) == MockProfileScenarios.REFUSED_ID ->
                responses.invalid("contactMessage", "REFUSED")

            body.displayName != null &&
                body.displayName.trim().codePointCount(
                    0,
                    body.displayName.trim().length
                ) !in 1..ProfileRules.DISPLAY_NAME_MAX_LENGTH ->
                responses.invalid("displayName", "INVALID_LENGTH")

            body.visibility !in VISIBILITIES -> responses.invalid("visibility", "INVALID")

            message != null && message.codePointCount(0, message.length) >
                ProfileRules.CONTACT_MESSAGE_MAX_LENGTH ->
                responses.invalid("contactMessage", "TOO_LONG")

            body.expectedRevision != me.revision ->
                responses.error(MockResponses.HTTP_CONFLICT, "REVISION_CONFLICT")

            else -> {
                val updated = me.copy(
                    visibility = body.visibility,
                    displayName = body.displayName?.trim() ?: me.displayName,
                    contactMessage = message?.takeIf { it.isNotBlank() },
                    revision = me.revision + 1
                )
                state.social.replace(updated)
                Response.success(HTTP_OK, updated.toOwn())
            }
        }
    }

    override suspend fun profile(profileId: String): Response<PublicProfileDto> = answer {
            state,
            me
        ->
        val other = state.social.profile(profileId)
        if (other != null && state.social.canSee(me.id, other.id)) {
            Response.success(
                HTTP_OK,
                PublicProfileDto(
                    other.id,
                    other.username,
                    other.visibility,
                    other.displayName,
                    other.avatarUrl
                )
            )
        } else {
            responses.error(MockResponses.HTTP_NOT_FOUND, "PROFILE_NOT_FOUND")
        }
    }

    private suspend fun <T> answer(block: (MockState, StoredProfile) -> Response<T>): Response<T> {
        delay(latencyMillis)
        val identity = server.currentIdentity()
        return server.transaction { state ->
            val (id, username) = state.socialIdentity(identity)
                ?: return@transaction responses.error(
                    MockResponses.HTTP_UNAUTHORIZED,
                    "UNAUTHORIZED"
                )
            when (scenario(id)) {
                MockProfileScenarios.OFFLINE_ID -> throw IOException("Simulated failure")

                MockProfileScenarios.SERVER_ERROR_ID ->
                    responses.error(MockResponses.HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")

                else -> block(state, state.social.profileOf(id, username))
            }
        }
    }

    private fun scenario(id: String): String? = id.takeIf { it in MockProfileScenarios.IDS }

    private fun StoredProfile.toOwn() =
        OwnProfileDto(id, username, visibility, contactMessage, revision, displayName, avatarUrl)

    private companion object {
        val VISIBILITIES = setOf("public", "private")
        const val DEFAULT_LATENCY_MILLIS = 800L
    }
}
