package ca.cstjean.pokeledger.domain.inventory

import ca.cstjean.pokeledger.domain.common.RequestFailure

/**
 * Why the photo of a copy was not sent, or not removed. [PermissionDenied] and [Unreadable] happen on the
 * phone, before anything is sent; the others come from the server or the network.
 */
sealed interface PhotoError {
    /** The camera permission was refused: the gallery still works. */
    data object PermissionDenied : PhotoError

    /** No camera application can take the photo: the gallery still works. */
    data object CameraUnavailable : PhotoError

    /** The chosen picture could not be read on the phone. */
    data object Unreadable : PhotoError

    /** Larger than [PhotoRules.MAX_BYTES], checked before sending and by the server (`413`). */
    data object TooLarge : PhotoError

    /** Not a JPEG, PNG or WebP picture (`415`). */
    data object UnsupportedType : PhotoError

    /** The copy is gone (removed on another phone). */
    data object NotFound : PhotoError

    data class Request(val failure: RequestFailure) : PhotoError
}

sealed interface PhotoResult {
    /** [possession] carries the photo now shown, or none after a removal. */
    data class Success(val possession: Possession) : PhotoResult

    data class Failed(val error: PhotoError) : PhotoResult
}

/** A picture to send, as read on the phone. */
class PhotoUpload(val bytes: ByteArray, val mimeType: String)

/** What the app checks before sending a photo; the server checks the same (proposed contract). */
object PhotoRules {
    /** 5 MiB: a phone photo of a card fits, and the server refuses more (`413`). */
    const val MAX_BYTES: Long = 5L * 1024 * 1024

    val TYPES = setOf("image/jpeg", "image/png", "image/webp")

    /** The error of a picture of [size] bytes and [mimeType], or null when it can be sent. */
    fun check(size: Long, mimeType: String?): PhotoError? = when {
        mimeType == null || mimeType !in TYPES -> PhotoError.UnsupportedType
        size > MAX_BYTES -> PhotoError.TooLarge
        size <= 0 -> PhotoError.Unreadable
        else -> null
    }
}

/**
 * The photo of one copy (a possession: a card in one finish), taken or chosen by the user, shown instead of
 * the catalog picture (P2A26E1-147). The server keeps it (P2A26E1-148, contract proposed).
 */
interface CardPhotoRepository {
    suspend fun upload(possessionId: String, photo: PhotoUpload): PhotoResult

    /** Removes the photo: the catalog picture is shown again. */
    suspend fun remove(possessionId: String): PhotoResult

    /**
     * Shows this copy in the inventory: its photo, or the picture of the card in its finish. The other copies
     * of the card stop being the one shown.
     */
    suspend fun setCover(possessionId: String): PhotoResult
}
