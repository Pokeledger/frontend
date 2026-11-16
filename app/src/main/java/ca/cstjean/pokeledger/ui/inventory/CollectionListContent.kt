@file:Suppress("TooManyFunctions") // A list of the Collection: states, grid, shelves.

package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.inventory.CollectionSummary
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardTile
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.ScrollToTopButton
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.finishLabel

// Content of a list of the Collection (Inventaire or Doubles): its controls, states, grid or shelves, doubles.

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
        .padding(vertical = 4.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }
    when {
        state.summaryLoading && !state.isLoading && !state.isRefreshing -> LoadingLine(
            stringResource(R.string.duplicates_loading),
            "duplicates_summary_loading"
        )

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

/**
 * A list of the Collection, pulled down to refresh. Its [header] (search and filters) is the first item of the
 * grid: it scrolls away with the cards, and « Remonter en haut » brings it back (P2A26E1-152). Every state
 * (loading, error, empty, cards, extensions) lives in the same grid, so the search field keeps its focus and
 * the keyboard while the list is read again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PullToRefreshList(
    state: InventoryUiState,
    actions: CollectionListActions,
    prefix: String,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {}
) {
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = actions.onPullToRefresh,
        modifier = modifier.fillMaxSize().testTag(InventoryTags.of(prefix, "refresh"))
    ) {
        val gridState = rememberSavedGridState(state, actions)
        val pastHeader by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 } }
        // The cards sit 12 dp from the edges; the rows of extensions slide from edge to edge.
        val edge = if (state.isByExtension) 0.dp else GRID_EDGE
        LazyVerticalGrid(
            columns = GridCells.Fixed(GRID_COLUMNS),
            state = gridState,
            contentPadding = PaddingValues(start = edge, end = edge, bottom = LIST_BOTTOM),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag(
                    if (state.isByExtension && state.shelves.isNotEmpty()) {
                        InventoryTags.SHELVES
                    } else {
                        InventoryTags.of(prefix, "grid")
                    }
                )
        ) {
            fullWidth(HEADER_KEY, edge) {
                Column {
                    header()
                    if (state.setsLoading && !state.isLoading && !state.isRefreshing) {
                        LoadingLine(
                            stringResource(R.string.inventory_loading),
                            "inventory_filters_loading"
                        )
                    }
                }
            }
            listBody(state, actions, prefix, edge)
        }
        ScrollToTopButton(
            visible = pastHeader,
            onScrollToTop = { gridState.animateScrollToItem(0) },
            tag = InventoryTags.of(prefix, "top")
        )
    }
}

/**
 * An item across the whole grid, from one edge of the screen to the other (over the 12 dp of the cards): the
 * controls and the messages keep their own margins, lined up with the title.
 */
private fun LazyGridScope.fullWidth(key: Any, edge: Dp, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) {
        Box(Modifier.fullBleed(edge)) { content() }
    }

private fun Modifier.fullBleed(edge: Dp) = layout { measurable, constraints ->
    val extra = edge.roundToPx()
    val width = constraints.maxWidth + 2 * extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

private fun LazyGridScope.listBody(
    state: InventoryUiState,
    actions: CollectionListActions,
    prefix: String,
    edge: Dp
) {
    val failure = state.failure
    val inset = Modifier.padding(horizontal = 16.dp)
    if (state.isLoading && !state.isEmptyList) {
        fullWidth("refreshing", edge) {
            LoadingLine(
                stringResource(textsOf(prefix).loading),
                InventoryTags.of(prefix, "loading")
            )
        }
    }
    when {
        state.inputError != null -> Unit

        state.isLoading && state.isEmptyList -> fullWidth("loading", edge) {
            LoadingLine(
                stringResource(textsOf(prefix).loading),
                InventoryTags.of(prefix, "loading")
            )
        }

        state.isEmptyList && failure != null -> fullWidth("failure", edge) {
            FailureWithRetry(
                failure,
                actions.onRetry,
                InventoryTags.of(prefix, "error"),
                InventoryTags.of(prefix, "retry")
            )
        }

        state.isEmptyList && !state.filter.isEmpty -> fullWidth("no-match", edge) {
            Column {
                InfoPanel(
                    title = stringResource(R.string.inventory_no_match_title),
                    message = stringResource(textsOf(prefix).noMatchMessage),
                    tag = InventoryTags.of(prefix, "no_match")
                )
                SecondaryPill(
                    onClick = actions.onClearFilters,
                    modifier = inset.testTag(InventoryTags.of(prefix, "clear_filters"))
                ) {
                    Text(stringResource(R.string.inventory_clear_filters))
                }
            }
        }

        state.isEmptyList -> fullWidth("empty", edge) {
            InfoPanel(
                title = stringResource(textsOf(prefix).emptyTitle),
                message = stringResource(textsOf(prefix).emptyMessage),
                tag = InventoryTags.of(prefix, "empty")
            )
        }

        state.isByExtension -> shelves(state, actions)

        else -> cards(state, actions, prefix)
    }
}

private fun LazyGridScope.shelves(state: InventoryUiState, actions: CollectionListActions) {
    items(state.shelves, key = { it.key }, span = { GridItemSpan(maxLineSpan) }) { shelf ->
        ShelfRow(shelf, actions)
    }
    fullWidth("shelves-footer", 0.dp) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.failure?.let {
                FailureWithRetry(it, actions.onRetry, InventoryTags.ERROR, InventoryTags.RETRY)
            }
            if (state.hasMore) {
                BusyButton(
                    text = stringResource(R.string.inventory_load_more),
                    busyText = stringResource(R.string.inventory_loading),
                    busy = state.isLoadingMore,
                    onClick = actions.onLoadMore,
                    modifier = Modifier.testTag(InventoryTags.MORE)
                )
            }
        }
    }
}

private fun LazyGridScope.cards(
    state: InventoryUiState,
    actions: CollectionListActions,
    prefix: String
) {
    val isDuplicates = prefix == InventoryTags.DUPLICATES
    // A failed refresh or page keeps the cards: the error is above them, where it is seen.
    state.failure?.let {
        fullWidth("error", GRID_EDGE) {
            FailureWithRetry(
                it,
                actions.onRetry,
                InventoryTags.of(prefix, "error"),
                InventoryTags.of(prefix, "retry")
            )
        }
    }
    items(state.cards, key = { it.card.id }) { owned ->
        if (isDuplicates) {
            CardTile(
                card = owned.card,
                subtitle = duplicatesDetail(owned),
                onClick = { actions.onOpenCard(owned) },
                tag = InventoryTags.duplicateCard(owned.card.id),
                finishes = owned.duplicated.map { it.finish },
                shine = owned.showcaseFinish,
                photoUrl = owned.photoUrl
            )
        } else {
            OwnedTile(owned, actions.onOpenCard)
        }
    }
    if (state.hasMore) {
        fullWidth("more", 0.dp) {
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
private const val HEADER_KEY = "header"
private val GRID_EDGE = 12.dp

// Room under the last card, so « Remonter en haut » never hides it.
private val LIST_BOTTOM = 80.dp
