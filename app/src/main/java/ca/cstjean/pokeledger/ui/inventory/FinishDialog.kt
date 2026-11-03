package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FinishSelector
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/** Choice of another finish for a possession; picking a chip applies it at once. */
@Composable
internal fun FinishDialog(editing: Possession, state: InventoryUiState, actions: InventoryActions) {
    AlertDialog(
        onDismissRequest = actions.onDismissEdit,
        title = { Text(stringResource(R.string.inventory_finish_dialog_title, editing.card.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FinishSelector(
                    available = editing.card.availableFinishes,
                    selected = editing.finish,
                    onSelect = actions.onSelectFinish,
                    enabled = !state.isChangingFinish
                )
                if (state.isChangingFinish) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                state.finishError?.let {
                    ErrorBanner(
                        text = stringResource(finishErrorMessage(it)),
                        modifier = Modifier.testTag(InventoryTags.DIALOG_ERROR)
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = actions.onDismissEdit,
                enabled = !state.isChangingFinish,
                modifier = Modifier.testTag(InventoryTags.DIALOG_CANCEL)
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    )
}

private fun finishErrorMessage(error: FinishError): Int = when (error) {
    FinishError.NotAvailable -> R.string.inventory_finish_error_not_available
    FinishError.NotFound -> R.string.inventory_finish_error_not_found
    FinishError.Overflow -> R.string.inventory_finish_error_overflow
    is FinishError.Request -> requestFailureMessage(error.failure)
}
