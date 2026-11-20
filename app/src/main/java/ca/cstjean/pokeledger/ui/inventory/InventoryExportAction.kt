package ca.cstjean.pokeledger.ui.inventory

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.SecondaryPill

/**
 * « Exporter », a pill beside « + Ajouter » in the title of the Collection: the same shape and
 * colours, with a download icon, and a spinner while the file is prepared. Its dialog explains the CSV before
 * the destination is chosen.
 */
@Composable
internal fun InventoryExportButton(viewModel: InventoryExportViewModel) {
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

    ExportPill(busy = status.busy, onClick = { showDetails = true })

    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            title = { Text(stringResource(R.string.inventory_export)) },
            text = { Text(stringResource(R.string.inventory_export_details)) },
            confirmButton = {
                PrimaryPill(onClick = {
                    showDetails = false
                    viewModel.prepare()
                }) { Text(stringResource(R.string.inventory_export_choose)) }
            },
            dismissButton = {
                SecondaryPill(onClick = { showDetails = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

// The pill itself: the shape and colours of « + Ajouter », a download icon or, while busy, a spinner.
@Composable
private fun ExportPill(busy: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.inventory_export)
    Surface(
        onClick = onClick,
        enabled = !busy,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(end = 8.dp)
            .testTag(InventoryExportTags.BUTTON)
            .semantics { contentDescription = description }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            // Icon only (its name is read by screen readers): the title « Collection » keeps its line.
            modifier = Modifier.padding(10.dp)
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Where the export stands (« Téléchargement… », « Inventaire exporté. », an error), in a discreet band at the top
 * of the list; nothing before the first export.
 */
@Composable
internal fun InventoryExportStatus(viewModel: InventoryExportViewModel) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val message = when (status) {
        ExportStatus.DOWNLOADING -> R.string.inventory_export_downloading
        ExportStatus.WRITING -> R.string.inventory_export_writing
        ExportStatus.SAVED -> R.string.inventory_export_saved
        ExportStatus.DOWNLOAD_FAILED -> R.string.inventory_export_download_error
        ExportStatus.WRITE_FAILED -> R.string.inventory_export_write_error
        ExportStatus.PICKER_FAILED -> R.string.inventory_export_picker_error
        else -> null
    } ?: return
    val failed = status == ExportStatus.DOWNLOAD_FAILED ||
        status == ExportStatus.WRITE_FAILED ||
        status == ExportStatus.PICKER_FAILED
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (failed) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (failed) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(InventoryExportTags.STATUS)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
