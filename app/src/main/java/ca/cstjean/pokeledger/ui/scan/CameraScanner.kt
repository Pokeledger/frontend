package ca.cstjean.pokeledger.ui.scan

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.compose.LocalLifecycleOwner
import ca.cstjean.pokeledger.domain.scan.OcrLine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * The camera and the OCR, the only code that touches CameraX and ML Kit. It cannot run on the JVM
 * (no camera), so it stays thin: everything it reads goes through [ScanViewModel]. It is checked by
 * the real-phone scenarios of docs/prototypes/ocr-prototype.md, and excluded from the Kover report.
 *
 * One picture at a time, kept in memory only: nothing is written to the phone.
 */
class CameraScanner {
    private val imageCapture = ImageCapture.Builder()
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
        .build()

    // Latin script model, bundled with the app: the cards are English and nothing is downloaded.
    // Created on the first picture: the screen opens without the camera permission, without ML Kit.
    private val recognizerHolder = lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val recognizer by recognizerHolder

    internal fun bind(
        provider: ProcessCameraProvider,
        owner: androidx.lifecycle.LifecycleOwner,
        view: PreviewView
    ) {
        val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
        provider.unbindAll()
        imageCapture.targetRotation = view.display.rotation
        val group = UseCaseGroup.Builder()
            .setViewPort(requireNotNull(view.viewPort))
            .addUseCase(preview)
            .addUseCase(imageCapture)
            .build()
        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group)
    }

    /**
     * Takes one picture and reads it. Exactly one of [onLines] and [onFailure] is called. [onPicture] receives
     * the picture itself and its rotation, before the reading, when it could be turned into a bitmap: the add
     * flow may offer it as the photo of the copy (P2A26E1-147). It stays in memory.
     */
    fun capture(
        context: Context,
        onLines: (List<OcrLine>) -> Unit,
        onFailure: () -> Unit,
        onPicture: (Bitmap, Int) -> Unit = { _, _ -> }
    ) {
        val main = ContextCompat.getMainExecutor(context)
        imageCapture.takePicture(
            PICTURES,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) = read(
                    image,
                    onLines = { lines -> main.execute { onLines(lines) } },
                    onFailure = { main.execute { onFailure() } },
                    onPicture = onPicture
                )

                override fun onError(exception: ImageCaptureException) {
                    Log.w(TAG, "The picture could not be taken", exception)
                    main.execute { onFailure() }
                }
            }
        )
    }

    private fun read(
        image: ImageProxy,
        onLines: (List<OcrLine>) -> Unit,
        onFailure: () -> Unit,
        onPicture: (Bitmap, Int) -> Unit
    ) {
        val rotation = image.imageInfo.rotationDegrees
        // One bitmap for the photo of the copy and, when needed, for the OCR.
        val bitmap = runCatching {
            val full = image.toBitmap()
            val crop = image.cropRect
            Bitmap.createBitmap(full, crop.left, crop.top, crop.width(), crop.height())
        }
            .onFailure { Log.w(TAG, "The picture could not be turned into a bitmap", it) }
            .getOrNull()
        bitmap?.let { onPicture(it, rotation) }
        // The photo height as the OCR sees it, once turned upright.
        val height = if (rotation % HALF_TURN == 0) bitmap?.height else bitmap?.width
        // The in-memory picture is not always backed by a media image (a JPEG made by CameraX is not):
        // the bitmap is the way that works for both.
        val input = runCatching {
            bitmap?.let { InputImage.fromBitmap(it, rotation) }
        }.onFailure { Log.w(TAG, "The picture could not be prepared for the OCR", it) }
            .getOrNull()
        if (input == null) {
            image.close()
            onFailure()
            return
        }
        recognizer.process(input)
            .addOnSuccessListener { text ->
                image.close()
                onLines(text.toLines(checkNotNull(height).toFloat()))
            }
            .addOnFailureListener {
                Log.w(TAG, "The OCR failed", it)
                image.close()
                onFailure()
            }
    }

    internal fun close() {
        if (recognizerHolder.isInitialized()) recognizer.close()
    }

    private fun Text.toLines(photoHeight: Float): List<OcrLine> = textBlocks
        .flatMap { it.lines }
        .mapNotNull { line ->
            line.boundingBox?.let {
                OcrLine(line.text, it.top / photoHeight, it.height() / photoHeight)
            }
        }

    private companion object {
        const val HALF_TURN = 180

        /**
         * The picture arrives here, off the main thread: turning it into a bitmap (for the photo of the copy and,
         * when needed, the OCR) takes a moment that must not freeze the screen. One for the whole process, never
         * shut down: a picture still on its way when the scan screen leaves must not be refused by a closed
         * executor (CameraX would throw on its own thread).
         */
        val PICTURES: Executor = Executors.newSingleThreadExecutor { task ->
            Thread(task, "scan-pictures").apply { isDaemon = true }
        }
        const val TAG = "CameraScanner"
    }
}

/** Live camera picture bound to the lifecycle. [onUnavailable] is called when the camera cannot start. */
@Composable
fun CameraPreview(
    scanner: CameraScanner,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context) }
    DisposableEffect(owner, scanner) {
        val future = ProcessCameraProvider.getInstance(context)
        // The provider the listener got: disposing never waits for the future on the main thread.
        var provider: ProcessCameraProvider? = null
        var active = true
        future.addListener(
            {
                // Left before the camera provider was ready: nothing is bound for a view that is gone.
                if (active) {
                    runCatching {
                        provider = future.get()
                        view.doOnLayout {
                            if (active) {
                                runCatching { scanner.bind(future.get(), owner, view) }
                                    .onFailure { onUnavailable() }
                            }
                        }
                    }.onFailure { onUnavailable() }
                }
            },
            ContextCompat.getMainExecutor(context)
        )
        onDispose {
            active = false
            provider?.let { runCatching { it.unbindAll() } }
        }
    }
    AndroidView(factory = { view }, modifier = modifier)
}
