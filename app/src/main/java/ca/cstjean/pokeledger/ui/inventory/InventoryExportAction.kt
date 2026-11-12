package ca.cstjean.pokeledger.ui.inventory

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R

@Composable
internal fun InventoryExportAction(viewModel: InventoryExportViewModel) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    var showDetails by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
        viewModel::destination
    )

    LaunchedEffect(status) {
        if (status == ExportStatus.READY) {
            viewModel.pickerOpened()
            try {
                picker.launch("pokeledger-inventory.csv")
            } catch (_: ActivityNotFoundException) {
                viewModel.pickerFailed()
            } catch (_: SecurityException) {
                viewModel.pickerFailed()
            }
        }
    }

    Column {
        // secondary (accentText) meets WCAG AA on the background; primary is only for fills.
        TextButton(
            onClick = { showDetails = true },
            enabled = !status.busy,
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.secondary
            )
        ) {
            Text(stringResource(R.string.inventory_export))
        }
        ExportFeedback(status)
    }

    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            title = { Text(stringResource(R.string.inventory_export)) },
            text = { Text(stringResource(R.string.inventory_export_details)) },
            confirmButton = {
                TextButton(onClick = {
                    showDetails = false
                    viewModel.prepare()
                }) { Text(stringResource(R.string.inventory_export_choose)) }
            },
            dismissButton = {
                TextButton(onClick = { showDetails = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ExportFeedback(status: ExportStatus) {
    val message = when (status) {
        ExportStatus.DOWNLOADING -> R.string.inventory_export_downloading
        ExportStatus.WRITING -> R.string.inventory_export_writing
        ExportStatus.SAVED -> R.string.inventory_export_saved
        ExportStatus.DOWNLOAD_FAILED -> R.string.inventory_export_download_error
        ExportStatus.WRITE_FAILED -> R.string.inventory_export_write_error
        ExportStatus.PICKER_FAILED -> R.string.inventory_export_picker_error
        else -> null
    }
    if (message != null) {
        Text(
            text = stringResource(message),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}
