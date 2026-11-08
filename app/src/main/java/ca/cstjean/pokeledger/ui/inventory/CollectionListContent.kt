package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.inventory.CollectionSummary
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardTile
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.finishLabel
import ca.cstjean.pokeledger.ui.common.ownedSummary
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

// Content of a list of the Collection (Inventaire or Doubles): states, grid, doubles.

/** Texts that differ between the Inventaire and Doubles lists. */
private data class ListTexts(
    val loading: Int,
    val emptyTitle: Int,
    val emptyMessage: Int,
    val noMatchMessage: Int
)

private fun textsOf(prefix: String) = if (prefix == InventoryTags.DUPLICATES) {
    ListTexts(
        loading = R.string.duplicates_loading,
        emptyTitle = R.string.duplicates_empty_title,
        emptyMessage = R.string.duplicates_empty_message,
        noMatchMessage = R.string.duplicates_no_match_message
    )
} else {
    ListTexts(
        loading = R.string.inventory_loading,
        emptyTitle = R.string.inventory_empty_title,
        emptyMessage = R.string.inventory_empty_message,
        noMatchMessage = R.string.inventory_no_match_message
    )
}

/** « 7 doubles · sur 4 cartes », following the filters of the tab; nothing while it loads. */
@Composable
internal fun DuplicatesSummary(state: InventoryUiState) {
    val summary = state.summary
    val modifier = Modifier
        .padding(horizontal = 16.dp, vertical = 4.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }
    when {
        summary != null -> Text(
            text = duplicatesSummaryText(summary),
            style = MaterialTheme.typography.titleSmall,
            modifier = modifier.testTag(InventoryTags.SUMMARY)
        )

        state.summaryFailed -> Text(
            text = stringResource(R.string.duplicates_summary_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.testTag(InventoryTags.SUMMARY_FAILED)
        )
    }
}

@Composable
internal fun duplicatesSummaryText(summary: CollectionSummary): String {
    val duplicates = pluralStringResource(
        R.plurals.duplicates_count,
        summary.duplicates.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        summary.duplicates
    )
    val cards = pluralStringResource(
        R.plurals.duplicates_over_cards,
        summary.distinctCards,
        summary.distinctCards
    )
    return stringResource(R.string.duplicates_summary, duplicates, cards)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PullToRefreshList(
    state: InventoryUiState,
    actions: CollectionListActions,
    prefix: String,
    modifier: Modifier = Modifier
) {
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = actions.onPullToRefresh,
        modifier = modifier.fillMaxSize().testTag(InventoryTags.of(prefix, "refresh"))
    ) {
        ListContent(state, actions, prefix)
    }
}

@Composable
private fun ListContent(state: InventoryUiState, actions: CollectionListActions, prefix: String) {
    val failure = state.failure
    val texts = textsOf(prefix)
    when {
        state.inputError != null -> Unit

        state.isLoading ->
            LoadingLine(stringResource(texts.loading), InventoryTags.of(prefix, "loading"))

        state.items.isEmpty() && failure != null -> Scrollable {
            FailureWithRetry(
                failure,
                actions.onRetry,
                InventoryTags.of(prefix, "error"),
                InventoryTags.of(prefix, "retry")
            )
        }

        state.items.isEmpty() && !state.filter.isEmpty -> Scrollable {
            InfoPanel(
                title = stringResource(R.string.inventory_no_match_title),
                message = stringResource(texts.noMatchMessage),
                tag = InventoryTags.of(prefix, "no_match")
            )
            OutlinedButton(
                onClick = actions.onClearFilters,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .testTag(InventoryTags.of(prefix, "clear_filters"))
            ) {
                Text(stringResource(R.string.inventory_clear_filters))
            }
        }

        state.items.isEmpty() -> Scrollable {
            InfoPanel(
                title = stringResource(texts.emptyTitle),
                message = stringResource(texts.emptyMessage),
                tag = InventoryTags.of(prefix, "empty")
            )
        }

        else -> CardGrid(state, actions, prefix)
    }
}

// A pull is only seen by a scrollable content: the panels scroll, even when they fit.
@Composable
private fun Scrollable(content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { content() }
}

@Composable
private fun CardGrid(state: InventoryUiState, actions: CollectionListActions, prefix: String) {
    val isDuplicates = prefix == InventoryTags.DUPLICATES
    Column(modifier = Modifier.fillMaxSize()) {
        // A failed refresh or page keeps the cards: the error is above them, where it is seen.
        state.failure?.let {
            ErrorBanner(
                stringResource(requestFailureMessage(it)),
                Modifier.padding(horizontal = 16.dp).testTag(InventoryTags.of(prefix, "error"))
            )
        }
        val gridState = rememberSavedGridState(state, actions)
        LazyVerticalGrid(
            columns = GridCells.Fixed(GRID_COLUMNS),
            state = gridState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(state.cards, key = { it.card.id }) { owned ->
                if (isDuplicates) {
                    CardTile(
                        card = owned.card,
                        subtitle = duplicatesDetail(owned),
                        onClick = { actions.onOpenCard(owned) },
                        tag = InventoryTags.duplicateCard(owned.card.id)
                    )
                } else {
                    CardTile(
                        card = owned.card,
                        subtitle = ownedSummary(owned),
                        onClick = { actions.onOpenCard(owned) },
                        tag = InventoryTags.card(owned.card.id),
                        badge = owned.duplicates.takeIf { it > 0 }?.let {
                            pluralStringResource(R.plurals.duplicates_count, it, it)
                        }
                    )
                }
            }
            if (state.hasMore) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    BusyButton(
                        text = stringResource(R.string.inventory_load_more),
                        busyText = stringResource(textsOf(prefix).loading),
                        busy = state.isLoadingMore,
                        onClick = actions.onLoadMore,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(InventoryTags.of(prefix, "more"))
                    )
                }
            }
        }
    }
}

/**
 * The grid position of this list, restored from the one saved when the grid left the screen (a card was
 * opened), and saved again when it leaves.
 */
@Composable
private fun rememberSavedGridState(
    state: InventoryUiState,
    actions: CollectionListActions
): LazyGridState {
    val listId = state.listId
    val gridState = rememberLazyGridState(state.initialScroll.index, state.initialScroll.offset)
    DisposableEffect(gridState, listId) {
        onDispose {
            actions.onSaveScroll(
                listId,
                gridState.firstVisibleItemIndex,
                gridState.firstVisibleItemScrollOffset
            )
        }
    }
    return gridState
}

/** « +1 Holo · +2 Reverse »: the extra copies of each finish that has some (Q7). */
@Composable
private fun duplicatesDetail(owned: OwnedCard): String = owned.duplicated.map {
    stringResource(
        R.string.duplicates_finish_extra,
        it.duplicates,
        stringResource(finishLabel(it.finish))
    )
}.joinToString(" · ")

private const val GRID_COLUMNS = 3
