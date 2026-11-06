package ca.cstjean.pokeledger.ui.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.binders.BinderSummary
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.binders.CardBindersUiState
import ca.cstjean.pokeledger.ui.binders.placeErrorMessage
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.FinishSelector
import ca.cstjean.pokeledger.ui.common.finishLabel
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/** Test tags of the dialogs of the card detail that deal with binders. */
object CardBinderTags {
    const val PICKER = "card_binder_picker"
    const val PICKER_CLOSE = "card_binder_picker_close"
    const val PICKER_EMPTY = "card_binder_picker_empty"
    const val PICKER_ERROR = "card_binder_picker_error"
    const val PICKER_PLACED = "card_binder_picker_placed"
    const val PICKER_LOADING = "card_binder_picker_loading"
    const val PICKER_FAILURE = "card_binder_picker_failure"
    const val PICKER_RETRY = "card_binder_picker_retry"
    const val REMOVE_DIALOG = "card_remove_dialog"
    const val REMOVE_CONFIRM = "card_remove_confirm"
    const val REMOVE_CANCEL = "card_remove_cancel"
    const val REMOVE_ERROR = "card_remove_error"
    const val UNOWNED_NOTE = "card_unowned_note"
    const val OPEN_GOALS = "card_open_goals"

    fun place(binderId: String) = "card_binder_place_$binderId"

    fun inBinder(binderId: String) = "card_binder_in_$binderId"

    fun removePossession(possessionId: String) = "card_remove_$possessionId"
}

/** Callbacks of the binder part of the card detail. */
data class CardBinderActions(
    val onPlace: (BinderSummary, Possession) -> Unit = { _, _ -> },
    val onRetry: () -> Unit = {},
    val onClose: () -> Unit = {}
)

/**
 * « Ajouter à un classeur »: pick the finish when the card is owned in several, then a binder. A binder that
 * holds the possession already is shown as such and cannot be picked again (RM-BND-04); the quantity owned is
 * never touched (RM-BND-03).
 */
@Composable
internal fun AddToBinderDialog(
    possessions: List<Possession>,
    state: CardBindersUiState,
    actions: CardBinderActions
) {
    var selectedId by rememberSaveable { mutableStateOf(possessions.first().id) }
    val selected = possessions.firstOrNull { it.id == selectedId } ?: possessions.first()
    AlertDialog(
        onDismissRequest = actions.onClose,
        modifier = Modifier.testTag(CardBinderTags.PICKER),
        title = { Text(stringResource(R.string.card_binder_picker_title, selected.card.name)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                if (possessions.size > 1) {
                    Text(stringResource(R.string.card_binder_picker_finish))
                    FinishSelector(
                        available = possessions.map { it.finish },
                        selected = selected.finish,
                        onSelect = { finish ->
                            possessions.firstOrNull { it.finish == finish }?.let {
                                selectedId =
                                    it.id
                            }
                        },
                        enabled = state.placingIn == null
                    )
                }
                PickerStatus(state, actions)
                PickerBinders(selected, state, actions)
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = actions.onClose,
                modifier = Modifier.testTag(CardBinderTags.PICKER_CLOSE)
            ) {
                Text(stringResource(R.string.card_binder_picker_close))
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    )
}

@Composable
private fun PickerStatus(state: CardBindersUiState, actions: CardBinderActions) {
    state.placedIn?.let {
        Text(
            text = stringResource(R.string.card_binder_placed, it),
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.testTag(CardBinderTags.PICKER_PLACED)
        )
    }
    state.placeError?.let {
        ErrorBanner(
            text = stringResource(placeErrorMessage(it)),
            modifier = Modifier.testTag(CardBinderTags.PICKER_ERROR)
        )
    }
    val failure = state.failure
    if (failure != null) {
        FailureWithRetry(
            failure,
            actions.onRetry,
            CardBinderTags.PICKER_FAILURE,
            CardBinderTags.PICKER_RETRY
        )
    }
}

@Composable
private fun PickerBinders(
    possession: Possession,
    state: CardBindersUiState,
    actions: CardBinderActions
) {
    when {
        state.isLoading && state.binders.isEmpty() -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.testTag(CardBinderTags.PICKER_LOADING)
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
            Text(stringResource(R.string.card_binder_loading))
        }

        state.binders.isEmpty() && state.failure == null -> Text(
            text = stringResource(R.string.card_binder_none),
            modifier = Modifier.testTag(CardBinderTags.PICKER_EMPTY)
        )

        else -> state.binders.forEach { binder ->
            val holds = possession.id in binder.possessionIds
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = binder.name, modifier = Modifier.weight(1f))
                if (holds) {
                    Text(
                        text = stringResource(R.string.card_binder_already),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag(CardBinderTags.inBinder(binder.id))
                    )
                } else {
                    Button(
                        onClick = { actions.onPlace(binder, possession) },
                        enabled = state.placingIn == null,
                        modifier = Modifier.testTag(CardBinderTags.place(binder.id))
                    ) {
                        Text(
                            stringResource(
                                if (state.placingIn == binder.id) {
                                    R.string.card_binder_adding
                                } else {
                                    R.string.card_binder_add
                                }
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Asks before removing a possession from the inventory (RM-INV-09). It says what follows: the places in
 * binders go with it, the goals and the wishlist stay. [holding] is how many binders are known to hold it, or
 * null when that could not be read.
 */
@Composable
internal fun RemovePossessionDialog(
    possession: Possession,
    holding: List<BinderSummary>?,
    state: CardDetailUiState,
    actions: CardDetailActions
) {
    AlertDialog(
        onDismissRequest = actions.onCancelRemove,
        modifier = Modifier.testTag(CardBinderTags.REMOVE_DIALOG),
        title = { Text(stringResource(R.string.card_remove_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(
                        R.string.card_remove_message,
                        possession.card.name,
                        stringResource(finishLabel(possession.finish)),
                        possession.quantity
                    )
                )
                Text(bindersConsequence(holding))
                Text(stringResource(R.string.card_remove_goals_kept))
                state.removeFailure?.let {
                    Column(modifier = Modifier.testTag(CardBinderTags.REMOVE_ERROR)) {
                        ErrorBanner(stringResource(requestFailureMessage(it)))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = actions.onConfirmRemove,
                enabled = !state.isRemoving,
                modifier = Modifier.testTag(CardBinderTags.REMOVE_CONFIRM)
            ) {
                Text(
                    stringResource(
                        if (state.isRemoving) {
                            R.string.card_removing
                        } else {
                            R.string.card_remove_confirm
                        }
                    )
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = actions.onCancelRemove,
                enabled = !state.isRemoving,
                modifier = Modifier.testTag(CardBinderTags.REMOVE_CANCEL)
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    )
}

@Composable
private fun bindersConsequence(holding: List<BinderSummary>?): String = when {
    holding == null -> stringResource(R.string.card_remove_binders_unknown)

    holding.isEmpty() -> stringResource(R.string.card_remove_binders_none)

    else -> pluralStringResource(
        R.plurals.card_remove_binders,
        holding.size,
        holding.size,
        holding.joinToString(", ") { "« ${it.name} »" }
    )
}
