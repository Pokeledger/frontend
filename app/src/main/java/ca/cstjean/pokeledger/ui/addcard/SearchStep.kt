package ca.cstjean.pokeledger.ui.addcard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardSummary
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/** First step: look a card up in the catalog, or go to the form for a card the catalog lacks. */
@Composable
internal fun SearchStep(state: AddCardUiState, actions: AddCardActions) {
    CardTextField(
        value = state.query,
        onValueChange = actions.onQueryChange,
        label = stringResource(R.string.add_search_label),
        tag = AddCardTags.QUERY,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onDone = actions.onSearch
    )
    BusyButton(
        text = stringResource(R.string.add_search_action),
        busyText = stringResource(R.string.add_search_loading),
        busy = state.isSearching,
        onClick = actions.onSearch,
        modifier = Modifier.testTag(AddCardTags.SEARCH)
    )
    val failure = state.searchFailure
    when {
        failure != null -> Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.testTag(AddCardTags.SEARCH_FAILURE)
        ) {
            ErrorBanner(stringResource(requestFailureMessage(failure)))
            SecondaryPill(
                onClick = actions.onSearch,
                modifier = Modifier.testTag(AddCardTags.SEARCH_RETRY)
            ) {
                Text(stringResource(R.string.action_retry))
            }
        }

        !state.isSearching && state.cards.isEmpty() -> Text(
            text = stringResource(R.string.add_search_empty),
            modifier = Modifier
                .testTag(AddCardTags.EMPTY)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
    state.cards.forEach { card -> CardChoice(card, onSelect = { actions.onSelectCard(card) }) }
    if (state.hasMore) {
        BusyButton(
            text = stringResource(R.string.add_search_more),
            busyText = stringResource(R.string.add_search_loading),
            busy = state.isLoadingMore,
            onClick = actions.onLoadMore,
            modifier = Modifier.testTag(AddCardTags.MORE)
        )
    }
    Text(
        text = stringResource(R.string.add_manual_prompt),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(top = 8.dp)
    )
    SecondaryPill(
        onClick = actions.onOpenManual,
        modifier = Modifier.fillMaxWidth().testTag(AddCardTags.MANUAL_OPEN)
    ) {
        Text(stringResource(R.string.add_manual_button))
    }
}

/** A card of a list the user can tap to choose it. */
@Composable
internal fun CardChoice(
    card: CatalogCard,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = AddCardTags.card(card.id)
) {
    // Panel of the mock-up ("Panneau" color).
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().testTag(tag)
    ) {
        CardSummary(
            card = card,
            modifier = Modifier
                .clickable(
                    onClickLabel = stringResource(R.string.add_pick_card, card.name),
                    role = Role.Button,
                    onClick = onSelect
                )
                .fillMaxWidth()
                .padding(16.dp)
        )
    }
}
