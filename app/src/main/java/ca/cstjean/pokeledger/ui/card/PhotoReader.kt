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
import androidx.core.graphics.scale
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoRules
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** A picture read on the phone: ready to send, or why it cannot be. */
sealed interface PhotoRead {
    data class Ready(val upload: PhotoUpload) : PhotoRead

    data class Refused(val error: PhotoError) : PhotoRead
}

/**
 * Reads a picture taken or chosen on the phone. A JPEG, PNG or WebP picture within [PhotoRules.MAX_BYTES] is
 * sent as it is; any other picture the phone can decode (a large camera photo, HEIC…) is reduced so that its
 * longest side is [MAX_SIDE] pixels at most, turned upright and re-encoded in JPEG. What cannot be decoded is
 * refused, never sent; a file larger than [MAX_READ_BYTES] is refused without being read whole. To call
 * outside the main thread.
 */
object PhotoReader {
    const val MAX_SIDE = 2048

    /** 40 MiB: far above any phone photo, low enough never to fill the memory of the app. */
    const val MAX_READ_BYTES = 40 * 1024 * 1024

    private const val JPEG_QUALITY = 85
    private const val JPEG = "image/jpeg"
    private const val CHUNK = 64 * 1024

    fun read(resolver: ContentResolver, uri: Uri, mimeType: String? = null): PhotoRead {
        val bytes = try {
            resolver.openInputStream(uri)?.use { readAtMost(it, MAX_READ_BYTES) }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
        return when {
            bytes == null -> PhotoRead.Refused(PhotoError.Unreadable)
            bytes.size > MAX_READ_BYTES -> PhotoRead.Refused(PhotoError.TooLarge)
            else -> prepare(bytes, mimeType ?: resolver.getType(uri))
        }
    }

    /** At most [limit] + 1 bytes of [input]: one more than [limit] says the file is too large. */
    fun readAtMost(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(CHUNK)
        while (out.size() <= limit) {
            val read = input.read(buffer, 0, minOf(buffer.size, limit + 1 - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /** [bytes] of [mimeType] as they will be sent, or why they cannot be. */
    fun prepare(bytes: ByteArray, mimeType: String?): PhotoRead = when {
        bytes.isEmpty() -> PhotoRead.Refused(PhotoError.Unreadable)

        PhotoRules.check(bytes.size.toLong(), mimeType) == null ->
            PhotoRead.Ready(PhotoUpload(bytes, checkNotNull(mimeType)))

        else -> {
            val decoded = forCropping(PhotoUpload(bytes, mimeType.orEmpty()))
            decoded?.let(::encode) ?: PhotoRead.Refused(
                if (mimeType in
                    PhotoRules.TYPES
                ) {
                    PhotoError.TooLarge
                } else {
                    PhotoError.UnsupportedType
                }
            )
        }
    }

    /**
     * A picture already in memory (the photo of the scan), turned by [rotation] degrees, reduced and encoded
     * like any other.
     */
    fun fromBitmap(bitmap: Bitmap, rotation: Int): PhotoRead =
        encode(rotate(scaled(bitmap), rotation))

    private fun encode(bitmap: Bitmap): PhotoRead {
        val bytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
        return PhotoRules.check(bytes.size.toLong(), JPEG)?.let { PhotoRead.Refused(it) }
            ?: PhotoRead.Ready(PhotoUpload(bytes, JPEG))
    }

    // Decoded at the largest power-of-two reduction that keeps at least MAX_SIDE: never a full 50 Mpx bitmap.
    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    /** [bitmap] with its longest side at [MAX_SIDE] pixels at most, in proportion. */
    fun scaled(bitmap: Bitmap): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= MAX_SIDE) return bitmap
        val ratio = MAX_SIDE.toFloat() / longest
        return bitmap.scale(
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1)
        )
    }

    /** Bounded upright bitmap for the crop editor; decoding always happens off the UI thread. */
    fun forCropping(upload: PhotoUpload): Bitmap? = decode(upload.bytes)?.let {
        val orientation = try {
            ExifInterface(ByteArrayInputStream(upload.bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        }
        orient(scaled(it), orientation)
    }

    /** Applies EXIF rotation and reflection before the user chooses a crop. */
    internal fun orient(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)

                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(DEGREES_180.toFloat())

                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)

                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    postRotate(DEGREES_90.toFloat())
                    postScale(-1f, 1f)
                }

                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(DEGREES_90.toFloat())

                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    postRotate(DEGREES_270.toFloat())
                    postScale(-1f, 1f)
                }

                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(DEGREES_270.toFloat())
            }
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun rotate(bitmap: Bitmap, degrees: Int): Bitmap = if (degrees % FULL_TURN == 0) {
        bitmap
    } else {
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private const val DEGREES_90 = 90
    private const val DEGREES_180 = 180
    private const val DEGREES_270 = 270
    private const val FULL_TURN = 360
}
