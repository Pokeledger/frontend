package ca.cstjean.pokeledger.ui.card

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The preview and saved photo use the very same crop, in upright bitmap coordinates. */
@Composable
internal fun PhotoCropDialog(
    upload: PhotoUpload,
    onConfirm: (PhotoRead) -> Unit,
    onCancel: () -> Unit
) {
    var source by remember(upload) { mutableStateOf<Bitmap?>(null) }
    var preview by remember(upload) { mutableStateOf<Bitmap?>(null) }
    var crop by rememberSaveable { mutableStateOf(PhotoCrop()) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(upload) {
        source = withContext(Dispatchers.Default) {
            runCatching { PhotoReader.forCropping(upload) }.getOrNull()
        }
        if (source == null) onConfirm(PhotoRead.Refused(PhotoError.Unreadable))
    }
    LaunchedEffect(source, crop) {
        preview = source?.let { bitmap ->
            withContext(Dispatchers.Default) { runCatching { crop.apply(bitmap) }.getOrNull() }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onCancel() },
        title = { Text(stringResource(R.string.photo_crop_title)) },
        text = { CropControls(preview, crop, !saving) { crop = it } },
        confirmButton = {
            TextButton(enabled = source != null && !saving, onClick = {
                saving = true
                val bitmap = checkNotNull(source)
                scope.launch {
                    // Out of memory or a failed encoding must not leave the dialog locked.
                    val result = withContext(Dispatchers.Default) {
                        runCatching { PhotoReader.fromBitmap(crop.apply(bitmap), 0) }
                            .getOrElse { PhotoRead.Refused(PhotoError.Unreadable) }
                    }
                    saving = false
                    onConfirm(result)
                }
            }) { Text(stringResource(R.string.photo_crop_save)) }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onCancel) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun CropControls(
    preview: Bitmap?,
    crop: PhotoCrop,
    enabled: Boolean,
    onChange: (PhotoCrop) -> Unit
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        preview?.let {
            Image(
                it.asImageBitmap(),
                null,
                Modifier.fillMaxWidth().heightIn(max = 240.dp).aspectRatio(PhotoCrop.RATIO)
            )
        }
        CropSlider(
            stringResource(R.string.photo_crop_zoom),
            crop.zoom,
            enabled,
            1f..PhotoCrop.MAX_ZOOM
        ) { onChange(crop.copy(zoom = it)) }
        CropSlider(stringResource(R.string.photo_crop_horizontal), crop.x, enabled) {
            onChange(crop.copy(x = it))
        }
        CropSlider(stringResource(R.string.photo_crop_vertical), crop.y, enabled) {
            onChange(crop.copy(y = it))
        }
    }
}

@Composable
private fun CropSlider(
    label: String,
    value: Float,
    enabled: Boolean,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    onChange: (Float) -> Unit
) {
    Text(label)
    Slider(
        value,
        onChange,
        enabled = enabled,
        valueRange = range,
        modifier = Modifier.semantics {
            contentDescription =
                label
        }
    )
}

/** Fractions along the space left around a 5:7 crop; independent of device density. */
internal data class PhotoCrop(val zoom: Float = 1f, val x: Float = 0.5f, val y: Float = 0.5f) :
    java.io.Serializable {
    fun apply(bitmap: Bitmap): Bitmap {
        val width = (
            minOf(
                bitmap.width.toFloat(),
                bitmap.height * RATIO
            ) / zoom
            ).toInt().coerceIn(1, bitmap.width)
        val height = (width / RATIO).toInt().coerceIn(1, bitmap.height)
        val left = ((bitmap.width - width) * x.coerceIn(0f, 1f)).toInt()
        val top = ((bitmap.height - height) * y.coerceIn(0f, 1f)).toInt()
        return Bitmap.createBitmap(bitmap, left, top, width, height)
    }

    companion object {
        const val MAX_ZOOM = 4f
        const val RATIO = 5f / 7f
    }
}
