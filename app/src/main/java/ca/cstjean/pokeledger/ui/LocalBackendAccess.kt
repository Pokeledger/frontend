package ca.cstjean.pokeledger.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import java.net.URI

// Android 17 (API 37) introduced ACCESS_LOCAL_NETWORK; older versions need no runtime request.
private const val LOCAL_NETWORK_SDK = 37

@Composable
fun LocalBackendAccess(content: @Composable () -> Unit) {
    val localHosts = setOf("10.0.2.2", "localhost", "127.0.0.1")
    val localAuth = !BuildConfig.MOCK_AUTH && URI(BuildConfig.AUTH_BASE_URL).host in localHosts
    val localCore = usesRealCore() && URI(BuildConfig.CORE_BASE_URL).host in localHosts
    val localBackend = localAuth || localCore
    if (!BuildConfig.DEBUG || Build.VERSION.SDK_INT < LOCAL_NETWORK_SDK ||
        !localBackend
    ) {
        content()
        return
    }

    val activity = requireNotNull(LocalActivity.current)
    val permission = Manifest.permission.ACCESS_LOCAL_NETWORK
    fun isGranted() =
        ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(isGranted()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
        blocked = !it && !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = isGranted()
    }

    // Do not create AppRoot (and its session/network work) before access is granted.
    if (granted) {
        content()
    } else {
        LocalBackendPermissionScreen(
            denied = denied,
            blocked = blocked,
            onAllow = { launcher.launch(permission) },
            onSettings = {
                activity.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${activity.packageName}")
                    )
                )
            }
        )
    }
}

/** At least one feature calls Core instead of its mock. */
private fun usesRealCore(): Boolean = listOf(
    BuildConfig.MOCK_CATALOG,
    BuildConfig.MOCK_INVENTORY,
    BuildConfig.MOCK_BINDERS,
    BuildConfig.MOCK_GOALS,
    BuildConfig.MOCK_HISTORY,
    BuildConfig.MOCK_PROFILE,
    BuildConfig.MOCK_TRADES,
    BuildConfig.MOCK_IMPORT,
    BuildConfig.MOCK_VALUATION
).any { mocked -> !mocked }

@Composable
internal fun LocalBackendPermissionScreen(
    denied: Boolean,
    blocked: Boolean,
    onAllow: () -> Unit,
    onSettings: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.safeDrawingPadding().verticalScroll(
                rememberScrollState()
            ).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Text(
                stringResource(R.string.local_backend_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                stringResource(
                    if (denied) R.string.local_backend_denied else R.string.local_backend_rationale
                )
            )
            PrimaryPill(onClick = if (blocked) onSettings else onAllow) {
                Text(
                    stringResource(
                        if (blocked) {
                            R.string.local_backend_settings
                        } else {
                            R.string.local_backend_allow
                        }
                    )
                )
            }
        }
    }
}
