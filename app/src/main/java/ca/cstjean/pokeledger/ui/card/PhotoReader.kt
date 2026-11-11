// minSdk 31: the framework ExifInterface reads streams; no androidx dependency is needed for that.
@file:SuppressLint("ExifInterface")

package ca.cstjean.pokeledger.ui.card

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoRules
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

/** A picture read on the phone: ready to send, or why it cannot be. */
sealed interface PhotoRead {
    data class Ready(val upload: PhotoUpload) : PhotoRead

    data class Refused(val error: PhotoError) : PhotoRead
}

/**
 * Reads a picture taken or chosen on the phone. A JPEG, PNG or WebP picture within [PhotoRules.MAX_BYTES] is
 * sent as it is; any other picture the phone can decode (a large camera photo, HEIC…) is reduced to
 * [MAX_SIDE] pixels and re-encoded in JPEG, upright. What cannot be decoded is refused, never sent. To call
 * outside the main thread.
 */
object PhotoReader {
    const val MAX_SIDE = 2048
    private const val JPEG_QUALITY = 85
    private const val JPEG = "image/jpeg"

    fun read(resolver: ContentResolver, uri: Uri, mimeType: String? = null): PhotoRead {
        val bytes = try {
            resolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } ?: return PhotoRead.Refused(PhotoError.Unreadable)
        return prepare(bytes, mimeType ?: resolver.getType(uri))
    }

    /** [bytes] of [mimeType] as they will be sent, or why they cannot be. */
    fun prepare(bytes: ByteArray, mimeType: String?): PhotoRead = when {
        bytes.isEmpty() -> PhotoRead.Refused(PhotoError.Unreadable)

        PhotoRules.check(bytes.size.toLong(), mimeType) == null ->
            PhotoRead.Ready(PhotoUpload(bytes, checkNotNull(mimeType)))

        else -> reduced(bytes, mimeType)
    }

    private fun reduced(bytes: ByteArray, mimeType: String?): PhotoRead {
        val reduced = reduce(bytes)
        return when {
            reduced == null -> PhotoRead.Refused(
                if (mimeType in
                    PhotoRules.TYPES
                ) {
                    PhotoError.TooLarge
                } else {
                    PhotoError.UnsupportedType
                }
            )

            else -> PhotoRules.check(reduced.size.toLong(), JPEG)?.let { PhotoRead.Refused(it) }
                ?: PhotoRead.Ready(PhotoUpload(reduced, JPEG))
        }
    }

    // Decoded at the smallest power-of-two scale that keeps MAX_SIDE, turned upright, then JPEG.
    private fun reduce(bytes: ByteArray): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val decoded = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        } else {
            null
        }
        return decoded?.let { rotate(it, rotationOf(bytes)) }?.let { upright ->
            ByteArrayOutputStream().use { out ->
                upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.toByteArray()
            }
        }
    }

    private fun rotationOf(bytes: ByteArray): Int = try {
        when (
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> DEGREES_90
            ExifInterface.ORIENTATION_ROTATE_180 -> DEGREES_180
            ExifInterface.ORIENTATION_ROTATE_270 -> DEGREES_270
            else -> 0
        }
    } catch (_: IOException) {
        0
    }

    private fun rotate(bitmap: Bitmap, degrees: Int): Bitmap = if (degrees == 0) {
        bitmap
    } else {
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private const val DEGREES_90 = 90
    private const val DEGREES_180 = 180
    private const val DEGREES_270 = 270
}
