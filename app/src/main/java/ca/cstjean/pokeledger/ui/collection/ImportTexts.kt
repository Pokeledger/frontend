package ca.cstjean.pokeledger.ui.collection

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.collection.ImportPreviewSummary
import ca.cstjean.pokeledger.domain.collection.ImportSummary

// The two counted sentences of the import, each count with its own plural ("1 ligne reconnue", not "1 lignes").

/** A count that only chooses the plural form; the exact value is still shown. */
private fun Long.toPluralCount(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

@Composable
internal fun importPreviewText(summary: ImportPreviewSummary): String = stringResource(
    R.string.import_summary,
    pluralStringResource(R.plurals.import_rows_recognized, summary.validRows, summary.validRows),
    pluralStringResource(
        R.plurals.import_copies_to_add,
        summary.copiesToAdd.toPluralCount(),
        summary.copiesToAdd
    ),
    pluralStringResource(
        R.plurals.import_rows_unrecognized,
        summary.unrecognized,
        summary.unrecognized
    ),
    pluralStringResource(R.plurals.import_rows_invalid, summary.invalidRows, summary.invalidRows)
)

@Composable
internal fun importDoneText(result: ImportSummary): String = stringResource(
    R.string.import_done,
    pluralStringResource(
        R.plurals.history_import_copies,
        result.copiesAdded.toPluralCount(),
        result.copiesAdded
    ),
    pluralStringResource(
        R.plurals.history_import_created,
        result.cardsCreated,
        result.cardsCreated
    ),
    pluralStringResource(
        R.plurals.history_import_updated,
        result.cardsUpdated,
        result.cardsUpdated
    ),
    pluralStringResource(
        R.plurals.history_import_unrecognized,
        result.unrecognized,
        result.unrecognized
    )
)
