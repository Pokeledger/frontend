package ca.cstjean.pokeledger.ui.valuation

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.valuation.CollectionValuation
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SecondaryPill

@Composable
fun ValuationRoute(viewModel: ValuationViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    ValuationScreen(state, onBack, viewModel::refresh)
}

@Composable
fun ValuationScreen(
    state: ValuationUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize()) {
        ScreenTitle(
            stringResource(R.string.valuation_title),
            onBack = onBack,
            backTag = ValuationTags.BACK
        ) {
            SecondaryPill(
                onClick = onRefresh,
                enabled = !state.isLoading && !state.isRefreshing,
                modifier = Modifier.testTag(ValuationTags.REFRESH)
            ) {
                Text(stringResource(R.string.valuation_refresh))
            }
        }
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            ValuationList(state, onRefresh)
        }
    }
}

/**
 * P2A26E1-205: with many cards, the summary stays on top, the filter and the order stick under the title
 * while the lines scroll, and each line holds on a single row; its price details unfold on a tap.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ValuationList(state: ValuationUiState, onRefresh: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf(ValuationFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(ValuationSort.VALUE) }
    // Only the lines unfolded are kept, not a flag per line seen: thousands of lines may scroll by.
    var unfolded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val valuation = state.valuation
    val shown = remember(valuation, filter, sort) {
        valuation?.visibleItems(filter, sort).orEmpty()
    }
    LazyColumn(
        contentPadding = PaddingValues(bottom = 16.dp),
        modifier = Modifier.fillMaxSize().testTag(ValuationTags.LIST)
    ) {
        statusItems(state, onRefresh)
        if (valuation == null) return@LazyColumn
        if (valuation.items.isEmpty()) {
            item {
                InfoPanel(
                    stringResource(R.string.valuation_empty_title),
                    stringResource(R.string.valuation_empty_message),
                    ValuationTags.EMPTY
                )
            }
            return@LazyColumn
        }
        item { ValuationSummary(valuation) }
        stickyHeader {
            ValuationControls(
                valuation = valuation,
                filter = filter,
                sort = sort,
                onFilter = { filter = it },
                onSort = { sort = it }
            )
        }
        if (shown.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.valuation_filter_none),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp).testTag(ValuationTags.FILTER_NONE)
                )
            }
        }
        items(shown, key = { it.id }) { item ->
            ValuationRow(
                item = item,
                currency = valuation.currency,
                expanded = item.id in unfolded,
                onToggle = {
                    unfolded = if (item.id in unfolded) unfolded - item.id else unfolded + item.id
                }
            )
        }
    }
}

// The loading line, and a failure with « Réessayer » (the last estimate, if any, marked as stale).
private fun LazyListScope.statusItems(state: ValuationUiState, onRefresh: () -> Unit) {
    if (state.isLoading) {
        item {
            LoadingLine(
                stringResource(R.string.valuation_loading),
                ValuationTags.LOADING
            )
        }
    }
    state.failure?.let { failure ->
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                if (state.valuation != null) {
                    ErrorBanner(
                        stringResource(R.string.valuation_stale),
                        Modifier.testTag(ValuationTags.STALE)
                    )
                }
                FailureWithRetry(
                    failure,
                    onRefresh,
                    ValuationTags.ERROR,
                    ValuationTags.RETRY
                )
            }
        }
    }
}

// The total first, then what it counts and what it leaves out; the warnings stay under them.
@Composable
private fun ValuationSummary(valuation: CollectionValuation) {
    ValuationPanel {
        Text(
            stringResource(R.string.valuation_total_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            valuation.total?.let { moneyText(it, valuation.currency) }
                ?: stringResource(R.string.valuation_total_unavailable),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }.testTag(ValuationTags.TOTAL)
        )
        Text(
            stringResource(R.string.valuation_as_of, dateText(valuation.estimatedAt)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // With a large font, the second tile goes under the first instead of breaking its words.
        FlowRow(
            maxItemsInEachRow = 2,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            val tile = Modifier.weight(1f).widthIn(min = TILE_MIN_WIDTH.dp)
            SummaryTile(
                value = valuation.pricedCopies.toString(),
                label = R.string.valuation_tile_priced,
                modifier = tile.testTag(ValuationTags.PRICED)
            )
            SummaryTile(
                value = valuation.unpricedCopies.toString(),
                label = R.string.valuation_tile_unpriced,
                detail = stringResource(
                    R.string.valuation_tile_unpriced_cards,
                    valuation.unpricedCards
                ),
                modifier = tile.testTag(ValuationTags.UNPRICED)
            )
        }
        if (valuation.sourceUnavailable) {
            ErrorBanner(stringResource(R.string.valuation_source_unavailable))
        }
        Text(
            stringResource(R.string.valuation_approximate),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (BuildConfig.MOCK_VALUATION) {
            Text(
                stringResource(R.string.valuation_demo),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

// A number and what it counts, read by TalkBack as one.
@Composable
private fun SummaryTile(
    value: String,
    @StringRes label: Int,
    modifier: Modifier = Modifier,
    detail: String? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.semantics(mergeDescendants = true) {}
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// Sticks under the title: what is listed, and in which order.
@Composable
private fun ValuationControls(
    valuation: CollectionValuation,
    filter: ValuationFilter,
    sort: ValuationSort,
    onFilter: (ValuationFilter) -> Unit,
    onSort: (ValuationSort) -> Unit
) {
    val counts = remember(valuation) { valuation.counts }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip(
                stringResource(R.string.valuation_filter_all, counts.all),
                filter == ValuationFilter.ALL,
                ValuationTags.filter(ValuationFilter.ALL)
            ) { onFilter(ValuationFilter.ALL) }
            ChoiceChip(
                stringResource(R.string.valuation_filter_priced, counts.priced),
                filter == ValuationFilter.PRICED,
                ValuationTags.filter(ValuationFilter.PRICED)
            ) { onFilter(ValuationFilter.PRICED) }
            ChoiceChip(
                stringResource(R.string.valuation_filter_unpriced, counts.unpriced),
                filter == ValuationFilter.UNPRICED,
                ValuationTags.filter(ValuationFilter.UNPRICED)
            ) { onFilter(ValuationFilter.UNPRICED) }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.valuation_sort),
                style = MaterialTheme.typography.labelLarge
            )
            ChoiceChip(
                stringResource(R.string.valuation_sort_value),
                sort == ValuationSort.VALUE,
                ValuationTags.sort(ValuationSort.VALUE)
            ) { onSort(ValuationSort.VALUE) }
            ChoiceChip(
                stringResource(R.string.valuation_sort_name),
                sort == ValuationSort.NAME,
                ValuationTags.sort(ValuationSort.NAME)
            ) { onSort(ValuationSort.NAME) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ChoiceChip(text: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        ),
        modifier = Modifier.testTag(tag)
    )
}

@Composable
private fun ValuationPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

private const val TILE_MIN_WIDTH = 120
