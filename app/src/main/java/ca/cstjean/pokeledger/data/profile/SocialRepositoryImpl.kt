package ca.cstjean.pokeledger.data.profile

import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.data.inventory.photoUrlOf
import ca.cstjean.pokeledger.data.profile.remote.SocialApi
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.Person
import ca.cstjean.pokeledger.domain.profile.SharedBinderSummary
import ca.cstjean.pokeledger.domain.profile.SharedEntry
import ca.cstjean.pokeledger.domain.profile.SocialPage
import ca.cstjean.pokeledger.domain.profile.SocialRepository
import ca.cstjean.pokeledger.domain.profile.SocialResult
import java.net.HttpURLConnection
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import javax.inject.Inject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response

class SocialRepositoryImpl @Inject constructor(
    private val api: SocialApi,
    private val caller: ApiCaller
) : SocialRepository {
    override suspend fun search(username: String, page: Int): SocialResult<SocialPage<Person>> =
        call({ api.search(username, page, PAGE_SIZE) }) { result ->
            SocialPage(
                result.items.map {
                    Person(requireNotNull(it.profile.toDomain()), it.canView, it.relationship)
                },
                result.page,
                result.total
            )
        }

    override suspend fun binders(
        profileId: String,
        page: Int
    ): SocialResult<SocialPage<SharedBinderSummary>> =
        call({ api.binders(profileId, page, PAGE_SIZE) }) { result ->
            SocialPage(
                result.items.map {
                    SharedBinderSummary(it.id, it.name, it.cardCount)
                },
                result.page,
                result.total
            )
        }

    override suspend fun binder(
        profileId: String,
        binderId: String,
        page: Int
    ): SocialResult<SocialPage<SharedEntry>> =
        call({ api.binder(profileId, binderId, page, PAGE_SIZE) }) { result ->
            SocialPage(
                result.items.map {
                    requireNotNull(Finish.fromApi(it.finish))
                    // Core answers this photo as a path relative to its base URL.
                    SharedEntry(
                        it.id,
                        requireNotNull(it.card.toDomain()),
                        it.finish,
                        photoUrlOf(it.photoUrl)
                    )
                },
                result.page,
                result.total
            )
        }

    override suspend fun avatar(photo: PhotoUpload?, revision: Int): SocialResult<OwnProfile> =
        call({
            if (photo == null) {
                api.removeAvatar(revision)
            } else {
                api.avatar(
                    MultipartBody.Part.createFormData(
                        "photo",
                        "avatar.jpg",
                        photo.bytes.toRequestBody(photo.mimeType.toMediaType())
                    ),
                    revision.toString().toRequestBody("text/plain".toMediaType())
                )
            }
        }) { requireNotNull(it.toDomain()) }

    private suspend fun <T, R> call(
        request: suspend () -> Response<T>,
        map: (T) -> R
    ): SocialResult<R> = when (val result = caller.execute(request)) {
        is ApiOutcome.Success -> try {
            SocialResult.Success(map(result.body))
        } catch (_: IllegalArgumentException) {
            SocialResult.Failure()
        }

        is ApiOutcome.Rejected -> SocialResult.Failure(
            result.error.statusCode == HttpURLConnection.HTTP_NOT_FOUND
        )

        is ApiOutcome.Failed -> SocialResult.Failure(failure = result.failure)
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}
