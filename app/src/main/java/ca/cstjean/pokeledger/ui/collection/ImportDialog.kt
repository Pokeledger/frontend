package ca.cstjean.pokeledger.ui.collection

import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.collection.ImportLimits
import ca.cstjean.pokeledger.domain.collection.ImportRow
import ca.cstjean.pokeledger.domain.collection.ImportRowStatus
import ca.cstjean.pokeledger.ui.common.BusyLabel
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.finishLabel
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * « Importer », a pill beside « Exporter » in the title of the Collection: its dialog explains the CSV, opens
 * the file picker, shows the preview (lines recognized or refused, quantities before and after) and confirms it.
 * Nothing is added before « Confirmer l'import »; closing the dialog forgets the file.
 */
@Composable
fun ImportButton(viewModel: ImportViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    ImportPill(onClick = { open = true })
    if (open) {
        ImportDialog(viewModel) {
            open = false
            viewModel.reset()
        }
    }
}

@Composable
private fun ImportDialog(viewModel: ImportViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberCsvPicker(viewModel)
    val busy = state.isPreviewing || state.isConfirming
    fun choose() {
        try {
            picker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain"))
        } catch (_: ActivityNotFoundException) {
            viewModel.fileChosen("", null)
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(stringResource(R.string.import_title)) },
        text = { ImportContent(state) },
        confirmButton = { ImportMainButton(state, viewModel, onClose, onChoose = ::choose) },
        dismissButton = {
            if (state.result == null) {
                TextButton(onClick = onClose, enabled = !busy) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )
}

/** What the dialog says at each step; the lines of the preview scroll inside it. */
@Composable
private fun ImportContent(state: ImportUiState) {
    val preview = state.preview
    val result = state.result
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            result != null -> Text(
                stringResource(
                    R.string.import_done,
                    result.copiesAdded,
                    result.cardsCreated,
                    result.cardsUpdated,
                    result.unrecognized
                ),
                modifier = Modifier.testTag(ImportTags.RESULT)
            )

            preview != null -> {
                state.fileName?.takeIf { it.isNotEmpty() }?.let {
                    Text(
                        stringResource(R.string.import_file, it),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    stringResource(
                        R.string.import_summary,
                        preview.summary.validRows,
                        preview.summary.copiesToAdd,
                        preview.summary.unrecognized,
                        preview.summary.invalidRows
                    ),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag(ImportTags.SUMMARY)
                )
                Text(
                    stringResource(R.string.import_cumulative),
                    style = MaterialTheme.typography.bodySmall
                )
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = ROWS_HEIGHT.dp)) {
                    items(preview.rows, key = { it.line }) { row ->
                        RowLine(row)
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }

            state.isPreviewing -> LoadingLine(
                stringResource(R.string.import_previewing),
                "import_previewing"
            )

            else -> Text(stringResource(R.string.import_explanation))
        }
        state.problem?.let {
            ErrorBanner(stringResource(it.message()), Modifier.testTag(ImportTags.PROBLEM))
        }
        state.failure?.let { ErrorBanner(stringResource(requestFailureMessage(it))) }
    }
}

@Composable
private fun RowLine(row: ImportRow) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("${ImportTags.ROW}_${row.line}"),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        val title = listOfNotNull(
            stringResource(R.string.import_line, row.line),
            row.card?.name,
            row.finish?.let { stringResource(finishLabel(it)) }
        ).joinToString(" · ")
        Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
        when (row.status) {
            ImportRowStatus.RECOGNIZED -> Text(
                stringResource(
                    R.string.import_row_change,
                    row.quantity ?: 0,
                    row.existingQuantity ?: 0,
                    row.resultingQuantity ?: 0
                ),
                style = MaterialTheme.typography.bodySmall
            )

            else -> Text(
                stringResource(
                    if (row.status == ImportRowStatus.UNRECOGNIZED) {
                        R.string.import_row_unrecognized
                    } else {
                        R.string.import_row_invalid
                    },
                    reasonText(row.reasonCode)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun reasonText(code: String?): String = stringResource(
    when (code) {
        "CARD_NOT_FOUND" -> R.string.import_reason_card
        "INVALID_FINISH" -> R.string.import_reason_finish
        "FINISH_UNAVAILABLE" -> R.string.import_reason_finish_unavailable
        "INVALID_QUANTITY" -> R.string.import_reason_quantity
        "QUANTITY_OVERFLOW" -> R.string.import_reason_overflow
        "INVALID_COLUMN_COUNT" -> R.string.import_reason_columns
        "MISSING_CARD_IDENTITY" -> R.string.import_reason_identity
        "AMBIGUOUS_CARD" -> R.string.import_reason_ambiguous
        "UNSUPPORTED_CARD_REPRESENTATION" -> R.string.import_reason_unsupported
        else -> R.string.import_reason_other
    }
)

private fun ImportProblem.message() = when (this) {
    ImportProblem.TOO_LARGE -> R.string.import_problem_too_large
    ImportProblem.UNSUPPORTED -> R.string.import_problem_unsupported
    ImportProblem.INVALID -> R.string.import_problem_invalid
    ImportProblem.STALE -> R.string.import_problem_stale
    ImportProblem.EXPIRED -> R.string.import_problem_expired
    ImportProblem.UNREADABLE -> R.string.import_problem_unreadable
    ImportProblem.PARTIAL -> R.string.import_problem_partial
}

/** Reads at most [limit] bytes (InputStream.readNBytes needs Android 13). */
internal fun readAtMost(stream: InputStream, limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_SIZE)
    while (out.size() < limit) {
        val read = stream.read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

private const val BUFFER_SIZE = 8192
private const val ROWS_HEIGHT = 280

/** The system file picker; the chosen file is read here (at most one byte over the limit) and given over. */
@Composable
private fun rememberCsvPicker(viewModel: ImportViewModel) = LocalContext.current.let { context ->
    val scope = rememberCoroutineScope()
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val (name, bytes) = withContext(Dispatchers.IO) {
                    val resolver = context.contentResolver
                    val name = runCatching {
                        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { cursor ->
                                if (cursor.moveToFirst()) cursor.getString(0) else null
                            }
                    }.getOrNull() ?: "import.csv"
                    val bytes = runCatching {
                        resolver.openInputStream(uri)?.use {
                            readAtMost(
                                it,
                                ImportLimits.MAX_BYTES + 1
                            )
                        }
                    }.getOrNull()
                    name to bytes
                }
                viewModel.fileChosen(name, bytes)
            }
        }
    }
}

/** The pill itself: the shape and colours of « Exporter », an upload icon, named for screen readers. */
@Composable
private fun ImportPill(onClick: () -> Unit) {
    val description = stringResource(R.string.import_open)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(end = 8.dp)
            .testTag(ImportTags.OPEN)
            .semantics { contentDescription = description }
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_upload),
            contentDescription = null,
            modifier = Modifier.padding(10.dp).size(20.dp)
        )
    }
}

/** The main button of the dialog: choose a file, confirm the preview, preview again, or close once done. */
@Composable
private fun ImportMainButton(
    state: ImportUiState,
    viewModel: ImportViewModel,
    onClose: () -> Unit,
    onChoose: () -> Unit
) {
    val busy = state.isPreviewing || state.isConfirming
    val stale = state.problem == ImportProblem.STALE || state.problem == ImportProblem.EXPIRED
    when {
        // After a partial import, only « Fermer »: the user checks the inventory before anything else.
        state.result != null || state.problem == ImportProblem.PARTIAL -> TextButton(
            onClick = onClose,
            modifier = Modifier.testTag(ImportTags.CLOSE_AFTER)
        ) {
            Text(stringResource(R.string.import_close))
        }

        state.preview != null -> TextButton(
            onClick = viewModel::confirm,
            enabled = !busy,
            modifier = Modifier.testTag(ImportTags.CONFIRM)
        ) {
            BusyLabel(
                stringResource(
                    if (state.isConfirming) R.string.import_confirming else R.string.import_confirm
                ),
                busy = state.isConfirming
            )
        }

        stale || state.failure != null -> TextButton(
            onClick = viewModel::preview,
            enabled = !busy,
            modifier = Modifier.testTag(ImportTags.PREVIEW_AGAIN)
        ) { Text(stringResource(R.string.import_preview_again)) }

        else -> TextButton(
            onClick = onChoose,
            enabled = !busy,
            modifier = Modifier.testTag(ImportTags.CHOOSE)
        ) {
            Text(
                stringResource(
                    if (state.fileName ==
                        null
                    ) {
                        R.string.import_choose
                    } else {
                        R.string.import_choose_other
                    }
                )
            )
        }
    }
}
