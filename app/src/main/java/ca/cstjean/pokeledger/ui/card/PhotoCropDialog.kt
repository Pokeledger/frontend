package ca.cstjean.pokeledger.ui.card

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen crop: the photo moves under a fixed frame (a circle for an avatar, a 5:7 card otherwise). Pinch to
 * zoom, drag to move, double-tap to zoom in or back out. The saved photo is exactly what the frame shows, in upright
 * bitmap coordinates. Screen readers get the same moves as custom actions.
 */
@Composable
internal fun PhotoCropDialog(
    upload: PhotoUpload,
    onConfirm: (PhotoRead) -> Unit,
    onCancel: () -> Unit,
    roundCrop: Boolean = false
) {
    var source by remember(upload) { mutableStateOf<Bitmap?>(null) }
    var crop by rememberSaveable {
        mutableStateOf(PhotoCrop(ratio = if (roundCrop) 1f else PhotoCrop.RATIO))
    }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(upload) {
        source = withContext(Dispatchers.Default) {
            runCatching { PhotoReader.forCropping(upload) }.getOrNull()
        }
        if (source == null) onConfirm(PhotoRead.Refused(PhotoError.Unreadable))
    }
    fun save() {
        val bitmap = source ?: return
        saving = true
        scope.launch {
            // Out of memory or a failed encoding must not leave the dialog locked.
            val result = withContext(Dispatchers.Default) {
                runCatching { PhotoReader.fromBitmap(crop.apply(bitmap), 0) }
                    .getOrElse { PhotoRead.Refused(PhotoError.Unreadable) }
            }
            saving = false
            onConfirm(result)
        }
    }
    Dialog(
        onDismissRequest = { if (!saving) onCancel() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(CropBackground)
                .safeDrawingPadding()
        ) {
            CropTopBar(
                enabled = !saving,
                canReset = source != null && !saving,
                onCancel = onCancel,
                onReset = { crop = crop.reset() }
            )
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val bitmap = source
                if (bitmap == null) {
                    CircularProgressIndicator(color = CropText)
                } else {
                    CropSurface(bitmap, crop, roundCrop, enabled = !saving) { change ->
                        crop =
                            change(crop)
                    }
                }
            }
            CropHint()
            PrimaryPill(
                onClick = ::save,
                enabled = source != null && !saving,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text(
                    stringResource(
                        if (saving) R.string.profile_saving else R.string.photo_crop_save
                    )
                )
            }
        }
    }
}

/** « Annuler », the title and « Réinitialiser », light on the dark crop background. */
@Composable
private fun CropTopBar(
    enabled: Boolean,
    canReset: Boolean,
    onCancel: () -> Unit,
    onReset: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SecondaryPill(enabled = enabled, onClick = onCancel) {
            Text(stringResource(R.string.action_cancel), color = CropText)
        }
        Text(
            stringResource(R.string.photo_crop_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = CropText,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        SecondaryPill(enabled = canReset, onClick = onReset) {
            Text(stringResource(R.string.photo_crop_reset), color = CropText)
        }
    }
}

@Composable
private fun CropHint() {
    Text(
        stringResource(R.string.photo_crop_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = CropMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)
    )
}

/** The photo under its frame: it follows the fingers, the frame never moves. */
@Composable
private fun CropSurface(
    bitmap: Bitmap,
    crop: PhotoCrop,
    roundCrop: Boolean,
    enabled: Boolean,
    onUpdate: ((PhotoCrop) -> PhotoCrop) -> Unit
) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val photoSize = IntSize(bitmap.width, bitmap.height)
    val update by rememberUpdatedState(onUpdate)
    val labels = CropLabels(
        zoomIn = stringResource(R.string.photo_crop_zoom_in),
        zoomOut = stringResource(R.string.photo_crop_zoom_out),
        left = stringResource(R.string.photo_crop_left),
        right = stringResource(R.string.photo_crop_right),
        up = stringResource(R.string.photo_crop_up),
        down = stringResource(R.string.photo_crop_down)
    )
    val description = stringResource(R.string.photo_crop_hint)
    Canvas(
        Modifier
            .fillMaxSize()
            .semantics {
                contentDescription = description
                if (enabled) customActions = cropActions(labels) { update(it) }
            }
            .pointerInput(bitmap, enabled) {
                if (!enabled) return@pointerInput
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val area = this.size.toSize()
                    // Applied to the live crop: several events between two frames all count.
                    update { latest ->
                        val box = cropFrame(area, latest.ratio)
                        latest.transformed(photoSize, box.width, centroid - box.topLeft, pan, zoom)
                    }
                }
            }
            .pointerInput(bitmap, enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onDoubleTap = { tap ->
                    val area = this.size.toSize()
                    update { latest ->
                        val box = cropFrame(area, latest.ratio)
                        val target = if (latest.zoom < DOUBLE_TAP_ZOOM) DOUBLE_TAP_ZOOM else 1f
                        latest.transformed(
                            photoSize,
                            box.width,
                            tap - box.topLeft,
                            Offset.Zero,
                            target / latest.zoom
                        )
                    }
                })
            }
    ) {
        val frame = cropFrame(this.size, crop.ratio)
        drawCropped(image, photoSize, crop, frame)
        drawMask(frame, roundCrop)
    }
}

private fun IntSize.toSize() = Size(width.toFloat(), height.toFloat())

private data class CropLabels(
    val zoomIn: String,
    val zoomOut: String,
    val left: String,
    val right: String,
    val up: String,
    val down: String
)

private fun cropActions(
    labels: CropLabels,
    apply: ((PhotoCrop) -> PhotoCrop) -> Unit
): List<CustomAccessibilityAction> {
    fun action(label: String, change: (PhotoCrop) -> PhotoCrop) = CustomAccessibilityAction(label) {
        apply(change)
        true
    }
    return listOf(
        action(labels.zoomIn) { it.zoomedBy(PhotoCrop.ZOOM_STEP) },
        action(labels.zoomOut) { it.zoomedBy(-PhotoCrop.ZOOM_STEP) },
        action(labels.left) { it.movedBy(-PhotoCrop.MOVE_STEP, 0f) },
        action(labels.right) { it.movedBy(PhotoCrop.MOVE_STEP, 0f) },
        action(labels.up) { it.movedBy(0f, -PhotoCrop.MOVE_STEP) },
        action(labels.down) { it.movedBy(0f, PhotoCrop.MOVE_STEP) }
    )
}

/** The frame: as large as the area allows with a margin, centred, at the crop ratio. */
private fun cropFrame(area: Size, ratio: Float): Rect {
    if (area.width <= 0f || area.height <= 0f) return Rect.Zero
    val maxWidth = area.width - 2 * FRAME_MARGIN
    val maxHeight = area.height - 2 * FRAME_MARGIN
    val width = minOf(maxWidth, maxHeight * ratio).coerceAtLeast(1f)
    val height = width / ratio
    val left = (area.width - width) / 2
    val top = (area.height - height) / 2
    return Rect(left, top, left + width, top + height)
}

private fun DrawScope.drawCropped(image: ImageBitmap, size: IntSize, crop: PhotoCrop, frame: Rect) {
    if (frame.isEmpty) return
    val scale = crop.scale(size, frame.width)
    val window = crop.window(size)
    val topLeft = Offset(frame.left - window.left * scale, frame.top - window.top * scale)
    clipRect {
        drawImage(
            image = image,
            dstOffset = IntOffset(topLeft.x.toInt(), topLeft.y.toInt()),
            dstSize = IntSize((size.width * scale).toInt(), (size.height * scale).toInt())
        )
    }
}

private fun DrawScope.drawMask(frame: Rect, round: Boolean) {
    if (frame.isEmpty) return
    val hole = Path().apply {
        if (round) {
            addOval(frame)
        } else {
            addRoundRect(RoundRect(frame, CornerRadius(CARD_CORNER, CARD_CORNER)))
        }
    }
    val mask = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(Offset.Zero, this@drawMask.size))
        addPath(hole)
    }
    drawPath(mask, CropScrim)
    drawPath(hole, CropText, style = Stroke(width = FRAME_STROKE))
}

/**
 * Where the frame sits in the photo. [zoom] 1 is the largest window of [ratio] inside the photo; [x] and [y] are
 * fractions of the room left around that window, so they do not depend on the screen.
 */
internal data class PhotoCrop(
    val zoom: Float = 1f,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val ratio: Float = RATIO
) : java.io.Serializable {
    fun apply(bitmap: Bitmap): Bitmap {
        val window = window(IntSize(bitmap.width, bitmap.height))
        return Bitmap.createBitmap(
            bitmap,
            window.left.toInt(),
            window.top.toInt(),
            window.width.toInt(),
            window.height.toInt()
        )
    }

    /** The cropped part of a photo of [size], in its pixels. */
    fun window(size: IntSize): Rect {
        val width = (minOf(size.width.toFloat(), size.height * ratio) / zoom)
            .toInt().coerceIn(1, size.width)
        val height = (width / ratio).toInt().coerceIn(1, size.height)
        val left = ((size.width - width) * x.coerceIn(0f, 1f)).toInt()
        val top = ((size.height - height) * y.coerceIn(0f, 1f)).toInt()
        return Rect(
            left.toFloat(),
            top.toFloat(),
            (left + width).toFloat(),
            (top + height).toFloat()
        )
    }

    /** Screen pixels per photo pixel when the frame is [frameWidth] wide. */
    fun scale(size: IntSize, frameWidth: Float): Float =
        frameWidth / window(size).width.coerceAtLeast(1f)

    /**
     * After a gesture: the photo point under the previous fingers ([centroid] − [pan], relative to the frame) ends
     * under [centroid], with the zoom multiplied by [zoomChange] and kept within 1…[MAX_ZOOM].
     */
    fun transformed(
        size: IntSize,
        frameWidth: Float,
        centroid: Offset,
        pan: Offset,
        zoomChange: Float
    ): PhotoCrop {
        if (frameWidth <= 0f || size.width <= 0 || size.height <= 0) return this
        val before = window(size)
        val scale = scale(size, frameWidth)
        val anchorX = before.left + (centroid.x - pan.x) / scale
        val anchorY = before.top + (centroid.y - pan.y) / scale
        val zoomed = copy(zoom = (zoom * zoomChange).coerceIn(1f, MAX_ZOOM))
        val after = zoomed.window(size)
        val newScale = zoomed.scale(size, frameWidth)
        val left = anchorX - centroid.x / newScale
        val top = anchorY - centroid.y / newScale
        return zoomed.copy(
            x = fraction(left, size.width - after.width),
            y = fraction(top, size.height - after.height)
        )
    }

    fun zoomedBy(step: Float) = copy(zoom = (zoom + step).coerceIn(1f, MAX_ZOOM))

    fun movedBy(dx: Float, dy: Float) =
        copy(x = (x + dx).coerceIn(0f, 1f), y = (y + dy).coerceIn(0f, 1f))

    fun reset() = PhotoCrop(ratio = ratio)

    private fun fraction(offset: Float, room: Float) =
        if (room <= 0f) CENTRE else (offset / room).coerceIn(0f, 1f)

    companion object {
        const val MAX_ZOOM = 4f
        const val RATIO = 5f / 7f
        const val ZOOM_STEP = 0.5f
        const val MOVE_STEP = 0.25f
        private const val CENTRE = 0.5f
    }
}

private const val DOUBLE_TAP_ZOOM = 2f
private const val FRAME_MARGIN = 48f
private const val FRAME_STROKE = 4f
private const val CARD_CORNER = 24f
private val CropBackground = Color(0xFF121212)
private val CropScrim = Color(0xB3000000)
private val CropText = Color(0xFFF5F5F5)
private val CropMuted = Color(0xFFCFCFCF)
