package ca.cstjean.pokeledger.ui.addcard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardSummary
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FinishSelector
import ca.cstjean.pokeledger.ui.common.quantityErrorMessage
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/** Second step: the chosen card, its finish and the number of copies to add. */
@Composable
internal fun DetailsStep(state: AddCardUiState, actions: AddCardActions) {
    val card = state.selected ?: return
    val busy = state.isSubmitting
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CardSummary(card)
            if (card.isLocal) {
                Text(
                    text = stringResource(R.string.manual_notice),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            TextButton(
                onClick = actions.onBack,
                enabled = !busy,
                modifier = Modifier.testTag(AddCardTags.CHANGE_CARD)
            ) {
                Text(
                    text = stringResource(R.string.add_change_card),
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
    Text(stringResource(R.string.add_finish_label), style = MaterialTheme.typography.titleMedium)
    FinishSelector(
        available = card.availableFinishes,
        selected = state.finish,
        onSelect = actions.onSelectFinish,
        enabled = !busy
    )
    Text(stringResource(R.string.add_quantity_label), style = MaterialTheme.typography.titleMedium)
    QuantityStepper(state, actions)
    state.failure?.let {
        ErrorBanner(
            text = stringResource(addFailureMessage(it)),
            modifier = Modifier.testTag(AddCardTags.FAILURE)
        )
    }
    BusyButton(
        text = stringResource(R.string.add_confirm),
        busyText = stringResource(R.string.add_confirming),
        busy = busy,
        onClick = actions.onConfirm,
        modifier = Modifier.testTag(AddCardTags.CONFIRM)
    )
}

// − and + around a text field: tapping is quick, and typing allows any quantity.
@Composable
private fun QuantityStepper(state: AddCardUiState, actions: AddCardActions) {
    val busy = state.isSubmitting
    val decrease = stringResource(R.string.add_quantity_decrease)
    val increase = stringResource(R.string.add_quantity_increase)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        OutlinedButton(
            onClick = actions.onDecrease,
            enabled = !busy,
            modifier = Modifier
                .width(56.dp)
                .padding(top = 4.dp)
                .testTag(AddCardTags.MINUS)
                .semantics { contentDescription = decrease }
        ) {
            Text("−")
        }
        CardTextField(
            value = state.quantityText,
            onValueChange = actions.onQuantityChange,
            label = stringResource(R.string.add_quantity_label),
            tag = AddCardTags.QUANTITY,
            error = state.quantityError?.let { stringResource(quantityErrorMessage(it)) },
            enabled = !busy,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            onDone = actions.onConfirm,
            modifier = Modifier.weight(1f)
        )
        OutlinedButton(
            onClick = actions.onIncrease,
            enabled = !busy,
            modifier = Modifier
                .width(56.dp)
                .padding(top = 4.dp)
                .testTag(AddCardTags.PLUS)
                .semantics { contentDescription = increase }
        ) {
            Text("+")
        }
    }
}

private fun addFailureMessage(failure: AddFailure): Int = when (failure) {
    AddFailure.CardNotFound -> R.string.add_error_card_not_found
    AddFailure.FinishNotAvailable -> R.string.add_error_finish_not_available
    AddFailure.Overflow -> R.string.add_error_overflow
    is AddFailure.Request -> requestFailureMessage(failure.failure)
}
