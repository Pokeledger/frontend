package ca.cstjean.pokeledger.ui.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.binders.BinderSummary
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityInput
import ca.cstjean.pokeledger.domain.inventory.QuantityRules
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.DangerPill
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FinishSelector
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.finishLabel
import ca.cstjean.pokeledger.ui.common.quantityErrorMessage
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/** Quantity and finish are submitted together, only after explicit confirmation. */
@Composable
internal fun FinishDialog(
    editing: Possession,
    state: CardDetailUiState,
    actions: CardDetailActions
) {
    AlertDialog(
        onDismissRequest = actions.onDismissEdit,
        title = { Text(stringResource(R.string.inventory_edit_title, editing.card.name)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                EditFields(editing, state, actions)
                Text(stringResource(R.string.inventory_merge_hint))
                if (state.isChangingFinish) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                }
                state.finishError?.let {
                    ErrorBanner(
                        text = stringResource(finishErrorMessage(it)),
                        modifier = Modifier.testTag(CardDetailTags.DIALOG_ERROR)
                    )
                }
            }
        },
        confirmButton = {
            PrimaryPill(
                onClick = actions.onSave,
                enabled = !state.isChangingFinish &&
                    state.finishError != FinishError.NotFound &&
                    state.quantityError == null &&
                    QuantityRules.parse(state.quantity) is QuantityInput.Valid &&
                    state.selectedFinish in editing.card.availableFinishes,
                modifier = Modifier.testTag(CardDetailTags.SAVE)
            ) {
                Text(stringResource(R.string.inventory_save))
            }
        },
        dismissButton = {
            SecondaryPill(
                onClick = actions.onDismissEdit,
                enabled = !state.isChangingFinish,
                modifier = Modifier.testTag(CardDetailTags.DIALOG_CANCEL)
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    )
}

@Composable
private fun EditFields(editing: Possession, state: CardDetailUiState, actions: CardDetailActions) {
    val enabled = !state.isChangingFinish && state.finishError != FinishError.NotFound
    CardTextField(
        value = state.quantity,
        onValueChange = actions.onChangeQuantity,
        label = stringResource(R.string.add_quantity_label),
        tag = CardDetailTags.QUANTITY,
        error = state.quantityError?.let { stringResource(quantityErrorMessage(it)) },
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
    FinishSelector(
        available = editing.card.availableFinishes,
        selected = state.selectedFinish,
        onSelect = actions.onSelectFinish,
        enabled = enabled
    )
}

@Composable
internal fun RemovalDialog(
    removing: Possession,
    holding: List<BinderSummary>?,
    state: CardDetailUiState,
    actions: CardDetailActions
) {
    AlertDialog(
        onDismissRequest = actions.onDismissRemove,
        title = { Text(stringResource(R.string.inventory_remove_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    pluralStringResource(
                        R.plurals.inventory_remove_message,
                        removing.quantity,
                        removing.quantity,
                        removing.card.name,
                        stringResource(finishLabel(removing.finish))
                    )
                )
                Text(bindersConsequence(holding))
                Text(stringResource(R.string.card_remove_goals_kept))
                if (state.isRemoving) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                }
                state.removeError?.let {
                    ErrorBanner(
                        text = stringResource(finishErrorMessage(it)),
                        modifier = Modifier.testTag(CardDetailTags.REMOVE_ERROR)
                    )
                }
            }
        },
        confirmButton = {
            DangerPill(
                onClick = actions.onConfirmRemove,
                enabled = !state.isRemoving && state.removeError != FinishError.NotFound,
                modifier = Modifier.testTag(CardDetailTags.REMOVE_CONFIRM)
            ) {
                Text(stringResource(R.string.inventory_remove))
            }
        },
        dismissButton = {
            SecondaryPill(
                onClick = actions.onDismissRemove,
                enabled = !state.isRemoving,
                modifier = Modifier.testTag(CardDetailTags.REMOVE_CANCEL)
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
