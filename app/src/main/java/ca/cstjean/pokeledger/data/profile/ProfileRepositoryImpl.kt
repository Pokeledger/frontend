package ca.cstjean.pokeledger.data.profile

import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.data.profile.remote.OwnProfileDto
import ca.cstjean.pokeledger.data.profile.remote.ProfileApi
import ca.cstjean.pokeledger.data.profile.remote.PublicProfileDto
import ca.cstjean.pokeledger.data.profile.remote.UpdateProfileDto
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.profile.ProfileSaveResult
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.profile.PublicProfileResult
import javax.inject.Inject

class ProfileRepositoryImpl @Inject constructor(
    private val api: ProfileApi,
    private val caller: ApiCaller
) : ProfileRepository {
    override suspend fun load(): ProfileLoadResult = when (
        val outcome = caller.execute {
            api.me()
        }
    ) {
        is ApiOutcome.Success -> outcome.body.toDomain()
            ?.let { ProfileLoadResult.Success(it) }
            ?: ProfileLoadResult.ServerError

        is ApiOutcome.Rejected -> ProfileLoadResult.ServerError

        is ApiOutcome.Failed -> when (outcome.failure) {
            RequestFailure.NETWORK -> ProfileLoadResult.NetworkError
            RequestFailure.SESSION_EXPIRED -> ProfileLoadResult.SessionExpired
            RequestFailure.SERVER, RequestFailure.TOO_MANY_REQUESTS -> ProfileLoadResult.ServerError
        }
    }

    override suspend fun save(draft: ProfileDraft, expectedRevision: Int): ProfileSaveResult {
        val body = UpdateProfileDto(
            visibility = draft.visibility.apiValue,
            contactMessage = draft.contactMessage.ifEmpty { null },
            expectedRevision = expectedRevision,
            displayName = draft.displayName
        )
        return when (val outcome = caller.execute { api.updateMe(body) }) {
            is ApiOutcome.Success -> outcome.body.toDomain()
                ?.let { ProfileSaveResult.Success(it) }
                ?: ProfileSaveResult.ServerError

            is ApiOutcome.Rejected -> when (outcome.error.code) {
                REVISION_CONFLICT -> ProfileSaveResult.Conflict
                VALIDATION_FAILED -> ProfileSaveResult.Rejected
                else -> ProfileSaveResult.ServerError
            }

            is ApiOutcome.Failed -> when (outcome.failure) {
                RequestFailure.NETWORK -> ProfileSaveResult.NetworkError

                RequestFailure.SESSION_EXPIRED -> ProfileSaveResult.SessionExpired

                RequestFailure.SERVER, RequestFailure.TOO_MANY_REQUESTS ->
                    ProfileSaveResult.ServerError
            }
        }
    }

    override suspend fun profile(profileId: String): PublicProfileResult =
        when (val outcome = caller.execute { api.profile(profileId) }) {
            is ApiOutcome.Success -> outcome.body.toDomain()
                ?.let { PublicProfileResult.Success(it) }
                ?: PublicProfileResult.ServerError

            is ApiOutcome.Rejected -> if (outcome.error.statusCode == HTTP_NOT_FOUND) {
                PublicProfileResult.NotFound
            } else {
                PublicProfileResult.ServerError
            }

            is ApiOutcome.Failed -> when (outcome.failure) {
                RequestFailure.NETWORK -> PublicProfileResult.NetworkError

                RequestFailure.SESSION_EXPIRED -> PublicProfileResult.SessionExpired

                RequestFailure.SERVER, RequestFailure.TOO_MANY_REQUESTS ->
                    PublicProfileResult.ServerError
            }
        }

    private companion object {
        const val REVISION_CONFLICT = "REVISION_CONFLICT"
        const val VALIDATION_FAILED = "VALIDATION_FAILED"
        const val HTTP_NOT_FOUND = 404
    }
}

/** An unknown visibility is a broken answer, not a guess: the caller shows a server error. */
internal fun OwnProfileDto.toDomain(): OwnProfile? = ProfileVisibility.fromApi(visibility)?.let {
    OwnProfile(
        id,
        username,
        it,
        contactMessage,
        revision,
        displayName,
        resolveAvatarUrl(avatarUrl)
    )
}

internal fun PublicProfileDto.toDomain(): PublicProfile? =
    ProfileVisibility.fromApi(visibility)?.let {
        PublicProfile(id, username, it, displayName, resolveAvatarUrl(avatarUrl))
    }
