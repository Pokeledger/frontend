package ca.cstjean.pokeledger.ui.card

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Opens the camera or the gallery; the picture comes back through the callbacks of [rememberPhotoPickers]. */
class PhotoPickers(val takePhoto: () -> Unit, val chooseFromGallery: () -> Unit)

/** What the pickers report: a picture read (or refused), nothing chosen, or a failure before any picture. */
class PhotoPickerCallbacks(
    val onRead: (PhotoRead) -> Unit,
    val onCancelled: () -> Unit,
    val onFailed: (PhotoError) -> Unit
)

/**
 * The camera (system camera application, `TakePicture`) and the gallery (photo picker: no storage permission).
 * The camera permission is asked when the user chooses the camera, never before; a refusal leaves the gallery.
 * The photo taken is written in the private cache of the application, shared with the camera application
 * through a FileProvider, and replaced by the next one. Needs a real phone: excluded from Kover like the scan.
 */
@Composable
fun rememberPhotoPickers(
    callbacks: PhotoPickerCallbacks,
    roundCrop: Boolean = false
): PhotoPickers {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(callbacks)
    val crop = rememberPendingCrop(roundCrop) { current }
    var captureUri by rememberSaveable { mutableStateOf<String?>(null) }

    fun deliver(uri: Uri, mimeType: String?) {
        scope.launch {
            val read = withContext(Dispatchers.IO) {
                PhotoReader.read(context.contentResolver, uri, mimeType)
            }
            if (read is PhotoRead.Ready) crop(read.upload) else current.onRead(read)
        }
    }

    val gallery =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null) current.onCancelled() else deliver(uri, null)
        }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = captureUri?.toUri()
        if (taken && uri != null) deliver(uri, JPEG) else current.onCancelled()
    }

    fun openCamera() {
        val uri = captureFileUri(context)
        captureUri = uri.toString()
        try {
            camera.launch(uri)
        } catch (_: ActivityNotFoundException) {
            current.onFailed(PhotoError.CameraUnavailable)
        }
    }

    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) openCamera() else current.onFailed(PhotoError.PermissionDenied)
        }

    return PhotoPickers(
        takePhoto = {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) openCamera() else permission.launch(Manifest.permission.CAMERA)
        },
        chooseFromGallery = {
            gallery.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    )
}

private const val JPEG = "image/jpeg"

/**
 * The photo waiting for its crop is kept in a private file, not in memory: a rotation or Android stopping the
 * application must not lose it while the crop dialog is open. Returns what hands a read photo to the dialog.
 */
@Composable
private fun rememberPendingCrop(
    roundCrop: Boolean,
    callbacks: () -> PhotoPickerCallbacks
): (PhotoUpload) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCrop by rememberSaveable { mutableStateOf<String?>(null) }
    var cropUpload by remember { mutableStateOf<PhotoUpload?>(null) }

    LaunchedEffect(pendingCrop) {
        val mimeType = pendingCrop
        cropUpload = mimeType?.let { withContext(Dispatchers.IO) { readPendingCrop(context, it) } }
        if (mimeType != null && cropUpload == null) {
            pendingCrop = null
            callbacks().onRead(PhotoRead.Refused(PhotoError.Unreadable))
        }
    }

    fun finish(result: () -> Unit) {
        pendingCrop = null
        cropUpload = null
        scope.launch { withContext(Dispatchers.IO) { pendingCropFile(context).delete() } }
        result()
    }

    cropUpload?.let { upload ->
        PhotoCropDialog(
            upload = upload,
            roundCrop = roundCrop,
            onConfirm = { read -> finish { callbacks().onRead(read) } },
            onCancel = { finish { callbacks().onCancelled() } }
        )
    }
    return { upload ->
        scope.launch {
            val kept = withContext(Dispatchers.IO) {
                runCatching { pendingCropFile(context).writeBytes(upload.bytes) }.isSuccess
            }
            // Without the file (storage full), the crop still happens, from memory: only a stop of the
            // application by Android would lose it then.
            if (kept) pendingCrop = upload.mimeType else cropUpload = upload
        }
    }
}

/** The single photo waiting for its crop, in the private cache, outside the folder the FileProvider shares. */
private fun pendingCropFile(context: Context) =
    File(File(context.cacheDir, "crop").apply { mkdirs() }, "pending")

private fun readPendingCrop(context: Context, mimeType: String): PhotoUpload? = runCatching {
    PhotoUpload(pendingCropFile(context).readBytes(), mimeType)
}.getOrNull()

/** The file the camera writes the photo into, in the private cache (see `xml/photo_paths.xml`). */
private fun captureFileUri(context: Context): Uri {
    val folder = File(context.cacheDir, "photos").apply { mkdirs() }
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.photos",
        File(folder, "capture.jpg")
    )
}
