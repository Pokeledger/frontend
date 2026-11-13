package ca.cstjean.pokeledger.data.inventory

import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.CardPhotoRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoResult
import ca.cstjean.pokeledger.domain.inventory.PhotoRules
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import javax.inject.Inject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response

/**
 * Sends and removes the photo of a copy (proposed contract, docs/api/inventory.md; backend P2A26E1-148).
 * Works the same with the real and the simulated API. A picture the server would refuse is refused here
 * first, without sending it.
 */
class CardPhotoRepositoryImpl @Inject constructor(
    private val api: InventoryApi,
    private val caller: ApiCaller,
    private val changes: InventoryChanges
) : CardPhotoRepository {

    override suspend fun upload(possessionId: String, photo: PhotoUpload): PhotoResult {
        PhotoRules.check(photo.bytes.size.toLong(), photo.mimeType)?.let {
            return PhotoResult.Failed(it)
        }
        val part = MultipartBody.Part.createFormData(
            PART_NAME,
            "photo.${extensionOf(photo.mimeType)}",
            photo.bytes.toRequestBody(photo.mimeType.toMediaType())
        )
        return result(changing { api.uploadPhoto(possessionId, part) })
    }

    override suspend fun remove(possessionId: String): PhotoResult =
        result(changing { api.removePhoto(possessionId) })

    override suspend fun setCover(possessionId: String): PhotoResult =
        result(changing { api.setCover(possessionId) })

    private fun result(outcome: ApiOutcome<PossessionDto>): PhotoResult = when (outcome) {
        is ApiOutcome.Success ->
            outcome.body.toDomain()?.let { PhotoResult.Success(it) }
                ?: PhotoResult.Failed(PhotoError.Request(RequestFailure.SERVER))

        is ApiOutcome.Rejected -> PhotoResult.Failed(
            when (outcome.error.code) {
                CODE_ITEM_NOT_FOUND -> PhotoError.NotFound
                CODE_PHOTO_TOO_LARGE -> PhotoError.TooLarge
                CODE_UNSUPPORTED_TYPE -> PhotoError.UnsupportedType
                else -> PhotoError.Request(RequestFailure.SERVER)
            }
        )

        is ApiOutcome.Failed -> PhotoResult.Failed(PhotoError.Request(outcome.failure))
    }

    // The photo shows on the inventory tiles: the lists read before it are stale, whatever the answer.
    private suspend fun <T> changing(call: suspend () -> Response<T>): ApiOutcome<T> = try {
        caller.execute(call)
    } finally {
        changes.changed()
    }

    private companion object {
        const val PART_NAME = "image"
        const val CODE_ITEM_NOT_FOUND = "ITEM_NOT_FOUND"
        const val CODE_PHOTO_TOO_LARGE = "PHOTO_TOO_LARGE"
        const val CODE_UNSUPPORTED_TYPE = "UNSUPPORTED_MEDIA_TYPE"

        fun extensionOf(mimeType: String) = when (mimeType) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
    }
}
