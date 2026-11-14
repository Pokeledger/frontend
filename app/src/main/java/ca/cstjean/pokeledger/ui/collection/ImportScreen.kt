package ca.cstjean.pokeledger.ui.collection

import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.finishLabel
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/** Collection › « Importer » (N2): choose a CSV, read its preview, then confirm. */
@Composable
fun ImportRoute(viewModel: ImportViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberCsvPicker(viewModel)
    // A whole screen (outside the tabs): the colours of the theme and room for the system bars.
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            TextButton(onClick = onClose) { Text(stringResource(R.string.import_back)) }
            ScreenTitle(stringResource(R.string.import_title))
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    stringResource(R.string.import_explanation),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    onClick = {
                        try {
                            picker.launch(
                                arrayOf("text/csv", "text/comma-separated-values", "text/plain")
                            )
                        } catch (_: ActivityNotFoundException) {
                            viewModel.fileChosen("", null)
                        }
                    },
                    enabled = !state.isPreviewing && !state.isConfirming,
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
                state.fileName?.takeIf {
                    it.isNotEmpty()
                }?.let { Text(stringResource(R.string.import_file, it)) }
                ImportStatus(state, viewModel)
            }
            state.preview?.takeIf { state.result == null }?.let { preview ->
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(preview.rows, key = { it.line }) { row ->
                        RowLine(row)
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
@Suppress("LongMethod") // One block per state of the import.
private fun ImportStatus(state: ImportUiState, viewModel: ImportViewModel) {
    val preview = state.preview
    val result = state.result
    when {
        state.isPreviewing -> LoadingLine(
            stringResource(R.string.import_previewing),
            "import_previewing"
        )

        result != null -> Text(
            stringResource(
                R.string.import_done,
                result.copiesAdded,
                result.cardsCreated,
                result.cardsUpdated,
                result.unrecognized
            ),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag(ImportTags.RESULT)
        )

        preview != null -> {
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
            BusyButton(
                text = stringResource(R.string.import_confirm),
                busyText = stringResource(R.string.import_confirming),
                busy = state.isConfirming,
                onClick = viewModel::confirm,
                modifier = Modifier.testTag(ImportTags.CONFIRM)
            )
        }
    }
    state.problem?.let { problem ->
        ErrorBanner(stringResource(problem.message()), Modifier.testTag(ImportTags.PROBLEM))
        if (problem == ImportProblem.STALE || problem == ImportProblem.EXPIRED) {
            Button(
                onClick = viewModel::preview,
                modifier = Modifier.testTag(ImportTags.PREVIEW_AGAIN)
            ) {
                Text(stringResource(R.string.import_preview_again))
            }
        }
    }
    state.failure?.let { failure ->
        ErrorBanner(stringResource(requestFailureMessage(failure)))
        OutlinedButton(onClick = if (preview != null) viewModel::confirm else viewModel::preview) {
            Text(stringResource(R.string.action_retry))
        }
    }
}

@Composable
private fun RowLine(row: ImportRow) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(
            horizontal = 16.dp,
            vertical = 8.dp
        ).testTag("${ImportTags.ROW}_${row.line}"),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        val title = listOfNotNull(
            stringResource(R.string.import_line, row.line),
            row.card?.name,
            row.finish?.let { stringResource(finishLabel(it)) }
        ).joinToString(" · ")
        Text(title, fontWeight = FontWeight.Bold)
        when (row.status) {
            ImportRowStatus.RECOGNIZED -> Text(
                stringResource(
                    R.string.import_row_change,
                    row.quantity ?: 0,
                    row.existingQuantity ?: 0,
                    row.resultingQuantity ?: 0
                )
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
        "FINISH_NOT_AVAILABLE" -> R.string.import_reason_finish_unavailable
        "INVALID_QUANTITY" -> R.string.import_reason_quantity
        "MISSING_COLUMNS" -> R.string.import_reason_columns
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
}

/** Reads at most [limit] bytes (InputStream.readNBytes needs Android 13). */
internal fun readAtMost(stream: java.io.InputStream, limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_SIZE)
    while (out.size() < limit) {
        val read = stream.read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

private const val BUFFER_SIZE = 8192

/** The system file picker; the chosen file is read here (at most one byte over the limit) and given over. */
@Composable
private fun rememberCsvPicker(viewModel: ImportViewModel) = LocalContext.current.let { context ->
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val resolver = context.contentResolver
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                ?: "import.csv"
            val bytes = runCatching {
                resolver.openInputStream(uri)?.use { readAtMost(it, ImportLimits.MAX_BYTES + 1) }
            }.getOrNull()
            viewModel.fileChosen(name, bytes)
        }
    }
}

/** « Importer » in the title of the Collection: an icon pill like « Exporter », named for screen readers. */
@Composable
fun ImportPill(onClick: () -> Unit) {
    val description = stringResource(R.string.import_open)
    Surface(
        onClick = onClick,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(end = 8.dp)
            .testTag(ImportTags.OPEN)
            .semantics { contentDescription = description }
    ) {
        androidx.compose.material3.Icon(
            painter = androidx.compose.ui.res.painterResource(R.drawable.ic_upload),
            contentDescription = null,
            modifier = Modifier.padding(10.dp).size(20.dp)
        )
    }
}
