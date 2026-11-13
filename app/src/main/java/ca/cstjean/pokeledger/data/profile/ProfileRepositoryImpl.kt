package ca.cstjean.pokeledger.data.profile

import android.util.Log
import ca.cstjean.pokeledger.data.profile.remote.ProfileApi
import ca.cstjean.pokeledger.data.profile.remote.ProfileDto
import ca.cstjean.pokeledger.data.profile.remote.UpdateProfileDto
import ca.cstjean.pokeledger.domain.profile.Profile
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.profile.ProfileSaveResult
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.SerializationException

class ProfileRepositoryImpl @Inject constructor(private val api: ProfileApi) : ProfileRepository {
    override suspend fun load(): ProfileLoadResult = guarded(
        operation = "load",
        network = ProfileLoadResult.NetworkError,
        server = ProfileLoadResult.ServerError
    ) {
        val response = api.profile()
        val body = response.body()
        when {
            response.isSuccessful && body != null -> ProfileLoadResult.Success(body.toDomain())
            response.code() == HTTP_UNAUTHORIZED -> ProfileLoadResult.SessionExpired
            else -> ProfileLoadResult.ServerError
        }
    }

    override suspend fun save(draft: ProfileDraft): ProfileSaveResult = guarded(
        operation = "save",
        network = ProfileSaveResult.NetworkError,
        server = ProfileSaveResult.ServerError
    ) {
        val response = api.updateProfile(
            UpdateProfileDto(
                displayName = draft.displayName.ifEmpty { null },
                bio = draft.bio.ifEmpty { null }
            )
        )
        val body = response.body()
        when {
            response.isSuccessful && body != null ->
                ProfileSaveResult.Success(body.toDomain())

            response.code() == HTTP_UNAUTHORIZED ->
                ProfileSaveResult.SessionExpired

            response.code() == HTTP_BAD_REQUEST || response.code() == HTTP_CONFLICT ->
                ProfileSaveResult.Rejected

            else -> ProfileSaveResult.ServerError
        }
    }

    private suspend inline fun <T> guarded(
        operation: String,
        network: T,
        server: T,
        call: () -> T
    ): T = try {
        call()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: IOException) {
        network
    } catch (_: SerializationException) {
        server
    } catch (@Suppress("TooGenericExceptionCaught") failure: RuntimeException) {
        Log.e(TAG, "Unexpected profile $operation failure: ${failure.javaClass.name}")
        server
    }

    private fun ProfileDto.toDomain() = Profile(
        email = email,
        username = username,
        displayName = displayName,
        bio = bio
    )

    private companion object {
        const val TAG = "ProfileRepository"
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_CONFLICT = 409
    }
}
