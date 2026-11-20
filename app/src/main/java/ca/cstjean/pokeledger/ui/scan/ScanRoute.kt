package ca.cstjean.pokeledger.ui.scan

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.ui.card.PhotoRead
import ca.cstjean.pokeledger.ui.card.PhotoReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The scan flow bound to [ScanViewModel] and to the phone's camera. The camera permission is asked
 * here, on the scan screen and after an explanation, never at launch. [onPick] receives the card the
 * user chose (nothing is added yet); [onManualSearch] receives the name that was read, if any, to
 * prefill the manual search; [onClose] leaves the scan. [flowId] gives each scan its own ViewModel, so a
 * new scan starts from the camera while coming back from the add flow keeps the candidates.
 */
@Composable
fun ScanRoute(
    flowId: Int,
    onClose: () -> Unit,
    onPick: (CatalogCard) -> Unit,
    onManualSearch: (String) -> Unit,
    viewModel: ScanViewModel = hiltViewModel(key = "scan-$flowId")
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scanner = remember { CameraScanner() }
    val scope = rememberCoroutineScope()
    // The OCR lives as long as the scan screen: it is not closed when the camera view leaves the screen
    // (that happens while a picture is being read, and the next picture needs it).
    DisposableEffect(scanner) { onDispose { scanner.close() } }

    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // After a refusal, no rationale means Android will not show the dialog again.
            val canAskAgain = context.findActivity()?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
            } ?: false
            viewModel.onPermissionResult(granted, canAskAgain)
        }

    // Seen again on every return: the user may have granted or revoked it in the settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onPermissionChecked(context.hasCameraPermission())
    }
    // A picture being read when the app goes to the background will not come back: start over.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onCaptureFailed() }

    BackHandler(onBack = onClose)
    ScanScreen(
        state = state,
        actions = ScanActions(
            onAllowCamera = { launcher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = { context.openAppSettings() },
            onCapture = {
                if (viewModel.beginCapture()) {
                    val capture = viewModel.captureId
                    scanner.capture(
                        context,
                        { viewModel.onRecognized(it, capture) },
                        { viewModel.onCaptureFailed(capture) },
                        onPicture = { bitmap, rotation ->
                            // Reduced and encoded off the main thread, while the OCR reads the picture.
                            scope.launch {
                                val read = withContext(Dispatchers.Default) {
                                    PhotoReader.fromBitmap(bitmap, rotation)
                                }
                                viewModel.onPhoto((read as? PhotoRead.Ready)?.upload, capture)
                            }
                        }
                    )
                }
            },
            onSelect = onPick,
            onLoadMore = viewModel::loadMore,
            onRetry = viewModel::retryMatch,
            onScanAgain = viewModel::scanAgain,
            onManualSearch = { onManualSearch(state.reading?.name.orEmpty()) }
        ),
        camera = { modifier ->
            CameraPreview(
                scanner,
                onUnavailable = viewModel::onCameraUnavailable,
                modifier = modifier
            )
        }
    )
}

private fun Context.hasCameraPermission() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.openAppSettings() {
    val intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
    // The activity itself: a plain context would need FLAG_ACTIVITY_NEW_TASK.
    (findActivity() ?: this).startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
