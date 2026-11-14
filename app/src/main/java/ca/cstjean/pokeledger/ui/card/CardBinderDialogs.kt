package ca.cstjean.pokeledger.ui.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.binders.BinderSummary
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.binders.CardBindersUiState
import ca.cstjean.pokeledger.ui.binders.placeErrorMessage
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.FinishSelector
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.SearchPill
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/** Test tags of the parts of the card detail that deal with binders. */
object CardBinderTags {
    const val PICKER = "card_binder_picker"
    const val PICKER_CLOSE = "card_binder_picker_close"
    const val PICKER_EMPTY = "card_binder_picker_empty"
    const val PICKER_ERROR = "card_binder_picker_error"
    const val PICKER_PLACED = "card_binder_picker_placed"
    const val PICKER_LOADING = "card_binder_picker_loading"
    const val PICKER_FAILURE = "card_binder_picker_failure"
    const val PICKER_RETRY = "card_binder_picker_retry"
    const val PICKER_SEARCH = "card_binder_picker_search"
    const val PICKER_SEARCHING = "card_binder_picker_searching"
    const val PICKER_NO_MATCH = "card_binder_picker_no_match"
    const val PICKER_SEARCH_FAILURE = "card_binder_picker_search_failure"
    const val PLACED_NOTE = "card_binder_placed_note"
    const val UNOWNED_NOTE = "card_unowned_note"
    const val OPEN_GOALS = "card_open_goals"

    fun place(binderId: String) = "card_binder_place_$binderId"

    fun inBinder(binderId: String) = "card_binder_in_$binderId"
}

/** Callbacks of the binder part of the card detail. */
data class CardBinderActions(
    val onPlace: (BinderSummary, Possession) -> Unit = { _, _ -> },
    val onRetry: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onSearch: (String) -> Unit = {},
    /** The picker closed by itself, after a placement that left nothing more to add. */
    val onClosedByItself: () -> Unit = {}
)

/**
 * « Ajouter à un classeur »: pick the finish when the card is owned in several, then a binder. A binder that
 * holds the possession already is shown as such and cannot be picked again (RM-BND-04); the quantity owned is
 * never touched (RM-BND-03). With many binders, a search by name narrows the list as the user types. It takes
 * the place of the card detail instead of opening a dialog window. The caller closes it once a placement left
 * no other binder to add the possession to (`state.closeRequested`).
 */
@Composable
internal fun AddToBinderPanel(
    possessions: List<Possession>,
    state: CardBindersUiState,
    actions: CardBinderActions,
    modifier: Modifier = Modifier
) {
    var selectedId by rememberSaveable { mutableStateOf(possessions.first().id) }
    val selected = possessions.firstOrNull { it.id == selectedId } ?: possessions.first()
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag(CardBinderTags.PICKER)
    ) {
        Text(
            text = stringResource(R.string.card_binder_picker_title, selected.card.name),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() }
        )
        if (possessions.size > 1) {
            Text(stringResource(R.string.card_binder_picker_finish))
            FinishSelector(
                available = possessions.map { it.finish },
                selected = selected.finish,
                onSelect = { finish ->
                    possessions.firstOrNull { it.finish == finish }?.let { selectedId = it.id }
                },
                enabled = state.placingIn == null
            )
        }
        PickerStatus(state, actions)
        if (state.binders.isNotEmpty()) {
            SearchPill(
                value = state.query,
                onValueChange = actions.onSearch,
                placeholder = stringResource(R.string.card_binder_search),
                tag = CardBinderTags.PICKER_SEARCH
            )
        }
        PickerBinders(selected, state, actions, Modifier.weight(1f))
        TextButton(
            onClick = actions.onClose,
            modifier = Modifier.testTag(CardBinderTags.PICKER_CLOSE)
        ) {
            Text(stringResource(R.string.card_binder_picker_close))
        }
    }
}

@Composable
private fun PickerStatus(state: CardBindersUiState, actions: CardBinderActions) {
    if (state.isLoading && state.binders.isNotEmpty()) {
        ca.cstjean.pokeledger.ui.common.LoadingLine(
            stringResource(R.string.card_binder_loading),
            CardBinderTags.PICKER_LOADING
        )
    }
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
    actions: CardBinderActions,
    modifier: Modifier = Modifier
) {
    when {
        state.isLoading && state.binders.isEmpty() -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier.testTag(CardBinderTags.PICKER_LOADING)
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
            Text(stringResource(R.string.card_binder_loading))
        }

        state.binders.isEmpty() && state.failure == null -> Text(
            text = stringResource(R.string.card_binder_none),
            modifier = modifier.testTag(CardBinderTags.PICKER_EMPTY)
        )

        else -> LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier.fillMaxWidth()
        ) {
            items(state.shown, key = { it.id }) { binder ->
                BinderChoice(binder, possession, state, actions)
            }
            item { SearchFooter(state) }
        }
    }
}

// What the search is doing: still looking, nothing matches, or it failed.
@Composable
private fun SearchFooter(state: CardBindersUiState) {
    val failure = state.searchFailure
    when {
        failure != null -> ErrorBanner(
            text = stringResource(requestFailureMessage(failure)),
            modifier = Modifier.testTag(CardBinderTags.PICKER_SEARCH_FAILURE)
        )

        state.isSearching -> ca.cstjean.pokeledger.ui.common.LoadingLine(
            stringResource(R.string.card_binder_searching),
            CardBinderTags.PICKER_SEARCHING
        )

        state.results?.isEmpty() == true -> Text(
            text = stringResource(R.string.card_binder_no_match),
            modifier = Modifier.testTag(CardBinderTags.PICKER_NO_MATCH)
        )
    }
}

@Composable
private fun BinderChoice(
    binder: BinderSummary,
    possession: Possession,
    state: CardBindersUiState,
    actions: CardBinderActions
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text = binder.name, modifier = Modifier.weight(1f))
        // N1.3: one entry per card: a binder holding this card in any finish is done.
        if (binder.possessionIds.isNotEmpty()) {
            Text(
                text = stringResource(R.string.card_binder_already),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(CardBinderTags.inBinder(binder.id))
            )
        } else {
            PrimaryPill(
                onClick = { actions.onPlace(binder, possession) },
                enabled = state.placingIn == null,
                modifier = Modifier.testTag(CardBinderTags.place(binder.id))
            ) {
                ca.cstjean.pokeledger.ui.common.BusyLabel(
                    busy = state.placingIn == binder.id,
                    text = stringResource(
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

/**
 * What follows a removal for the binders (RM-INV-09): the places in binders go with the possession.
 * [holding] is the binders known to hold it, or null when that could not be read.
 */
@Composable
internal fun bindersConsequence(holding: List<BinderSummary>?): String = when {
    holding == null -> stringResource(R.string.card_remove_binders_unknown)

    holding.isEmpty() -> stringResource(R.string.card_remove_binders_none)

    else -> pluralStringResource(
        R.plurals.card_remove_binders,
        holding.size,
        holding.size,
        holding.joinToString(", ") { "« ${it.name} »" }
    )
}
