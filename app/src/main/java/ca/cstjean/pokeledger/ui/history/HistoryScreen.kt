@file:Suppress("TooManyFunctions") // A Compose screen: one small composable per part.

package ca.cstjean.pokeledger.ui.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.history.CardMovement
import ca.cstjean.pokeledger.domain.history.HistoryCard
import ca.cstjean.pokeledger.domain.history.HistoryEvent
import ca.cstjean.pokeledger.domain.history.HistoryOrder
import ca.cstjean.pokeledger.domain.history.HistoryQuery
import ca.cstjean.pokeledger.domain.history.HistoryType
import ca.cstjean.pokeledger.domain.history.ImportEvent
import ca.cstjean.pokeledger.domain.history.ImportSummary
import ca.cstjean.pokeledger.domain.history.MovementKind
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.FinishBadge
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.printedNumber
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object HistoryTags {
    const val BACK = "history_back"
    const val LOADING = "history_loading"
    const val EMPTY = "history_empty"
    const val ERROR = "history_error"
    const val RETRY = "history_retry"
    const val REFRESH = "history_refresh"
    const val LIST = "history_list"
    const val LOADING_MORE = "history_loading_more"
    const val MORE_ERROR = "history_more_error"
    const val MORE_RETRY = "history_more_retry"
    const val REFRESH_ERROR = "history_refresh_error"
    const val FILTERS = "history_filters"

    /** The chip of a type; [type] null is « Tous ». */
    fun filter(type: HistoryType?) = "history_filter_${type?.apiValue ?: "all"}"

    fun order(order: HistoryOrder) = "history_order_${order.apiValue}"

    fun event(id: Int) = "history_event_$id"

    fun type(id: Int) = "history_type_$id"

    fun date(id: Int) = "history_date_$id"

    fun delta(id: Int) = "history_delta_$id"

    fun summary(id: Int) = "history_summary_$id"

    fun scanned(id: Int) = "history_scanned_$id"
}

data class HistoryActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onPullToRefresh: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onFilter: (HistoryType?) -> Unit = {},
    val onOrder: (HistoryOrder) -> Unit = {}
)

/** The history bound to [HistoryViewModel]. The caller reads it again each time it is shown. */
@Composable
fun HistoryRoute(viewModel: HistoryViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    HistoryScreen(
        state = state,
        actions = HistoryActions(
            onBack = onBack,
            onRetry = viewModel::refresh,
            onPullToRefresh = viewModel::pullToRefresh,
            onLoadMore = viewModel::loadMore,
            onFilter = viewModel::filterBy,
            onOrder = viewModel::sortBy
        )
    )
}

/**
 * « Historique »: each acquisition, removal, correction and import of the collection, newest first unless
 * reversed or narrowed to one type, with its date. Read only: nothing here restores the collection to an
 * earlier date (RM-HIS-06).
 */
@Composable
fun HistoryScreen(state: HistoryUiState, actions: HistoryActions, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenTitle(
            stringResource(R.string.history_title),
            onBack = actions.onBack,
            backTag = HistoryTags.BACK
        )
        FilterBar(state.query, actions)
        val failure = state.failure
        when {
            state.isLoading -> LoadingLine(
                stringResource(R.string.history_loading),
                HistoryTags.LOADING
            )

            state.events.isEmpty() && failure != null -> Pullable(state, actions) {
                FailureWithRetry(failure, actions.onRetry, HistoryTags.ERROR, HistoryTags.RETRY)
            }

            state.isEmpty -> Pullable(state, actions) {
                InfoPanel(
                    title = stringResource(R.string.history_empty_title),
                    message = stringResource(
                        if (state.query.type == null) {
                            R.string.history_empty_message
                        } else {
                            R.string.history_empty_filtered_message
                        }
                    ),
                    tag = HistoryTags.EMPTY
                )
            }

            else -> HistoryList(state, actions)
        }
    }
}

// « Tous » by default; one type at a time, and the dates newest or oldest first. A chip says it is chosen.
@Composable
private fun FilterBar(query: HistoryQuery, actions: HistoryActions) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(bottom = 8.dp).testTag(HistoryTags.FILTERS)
    ) {
        ChipRow {
            FilterChip(
                selected = query.type == null,
                onClick = { actions.onFilter(null) },
                label = { Text(stringResource(R.string.history_filter_all)) },
                modifier = Modifier.testTag(HistoryTags.filter(null))
            )
            HistoryType.entries.forEach { type ->
                FilterChip(
                    selected = query.type == type,
                    onClick = { actions.onFilter(type) },
                    label = { Text(stringResource(typeLabel(type))) },
                    modifier = Modifier.testTag(HistoryTags.filter(type))
                )
            }
        }
        ChipRow {
            HistoryOrder.entries.forEach { order ->
                FilterChip(
                    selected = query.order == order,
                    onClick = { actions.onOrder(order) },
                    label = { Text(stringResource(orderLabel(order))) },
                    modifier = Modifier.testTag(HistoryTags.order(order))
                )
            }
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp)
    ) {
        content()
    }
}

// The empty and error states can be pulled too: an event made on another phone shows up without leaving.
@Composable
private fun Pullable(
    state: HistoryUiState,
    actions: HistoryActions,
    content: @Composable () -> Unit
) {
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = actions.onPullToRefresh,
        modifier = Modifier.fillMaxSize().testTag(HistoryTags.REFRESH)
    ) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            content()
        }
    }
}

@Composable
private fun HistoryList(state: HistoryUiState, actions: HistoryActions) {
    val listState = rememberLazyListState()
    // The next page is read when the end of the list comes near; a failed page waits for « Réessayer ».
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= info.totalItemsCount - PREFETCH_DISTANCE
        }
    }
    LaunchedEffect(nearEnd, state.nextCursor, state.events.size, state.moreFailure) {
        if (nearEnd && state.hasMore && state.moreFailure == null) actions.onLoadMore()
    }
    val locale = LocalConfiguration.current.locales[0]
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = actions.onPullToRefresh,
        modifier = Modifier.fillMaxSize().testTag(HistoryTags.REFRESH)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag(HistoryTags.LIST),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            state.failure?.let { failure ->
                item {
                    ErrorBanner(
                        text = stringResource(requestFailureMessage(failure)),
                        modifier = Modifier.padding(
                            horizontal = 16.dp
                        ).testTag(HistoryTags.REFRESH_ERROR)
                    )
                }
            }
            items(state.events, key = { it.id }) { event -> EventRow(event, locale) }
            item { Footer(state, actions) }
        }
    }
}

@Composable
private fun Footer(state: HistoryUiState, actions: HistoryActions) {
    val moreFailure = state.moreFailure
    when {
        state.isLoadingMore ->
            LoadingLine(stringResource(R.string.history_loading_more), HistoryTags.LOADING_MORE)

        moreFailure != null -> Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp).testTag(HistoryTags.MORE_ERROR)
        ) {
            ErrorBanner(stringResource(requestFailureMessage(moreFailure)))
            SecondaryPill(
                onClick = actions.onLoadMore,
                modifier = Modifier.testTag(HistoryTags.MORE_RETRY)
            ) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }
}

@Composable
private fun EventRow(event: HistoryEvent, locale: Locale) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag(HistoryTags.event(event.id))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TypeLabel(event)
                Text(
                    text = formatEventDate(event.occurredAt, locale),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(
                        1f
                    ).padding(start = 10.dp).testTag(HistoryTags.date(event.id))
                )
            }
            when (event) {
                is CardMovement -> MovementDetails(event)
                is ImportEvent -> ImportDetails(event)
            }
        }
    }
}

// The type is written out, never only a color: acquisition, removal, correction or import.
@Composable
private fun TypeLabel(event: HistoryEvent) {
    val text = when (event) {
        is ImportEvent -> R.string.history_type_import
        is CardMovement -> movementLabel(event.kind)
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(
                horizontal = 10.dp,
                vertical = 4.dp
            ).testTag(HistoryTags.type(event.id))
        )
    }
}

@Composable
private fun MovementDetails(event: CardMovement) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.card.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            cardLine(event.card)?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = variationText(event.quantityDelta),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag(HistoryTags.delta(event.id))
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        event.previousFinish?.let {
            FinishBadge(it)
            Text(stringResource(R.string.history_finish_arrow))
        }
        FinishBadge(event.finish)
        if (event.scanned) ScannedBadge(event.id)
    }
}

// « Scanné »: this acquisition confirmed a card of the scan. Written out with the scan icon, never a color alone.
@Composable
private fun ScannedBadge(id: Int) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.testTag(HistoryTags.scanned(id))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_nav_scan),
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            Text(
                stringResource(R.string.history_scanned),
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun ImportDetails(event: ImportEvent) {
    val summary = event.summary
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.testTag(HistoryTags.summary(event.id))
    ) {
        Text(
            text = stringResource(
                R.string.history_import_summary,
                pluralStringResource(
                    R.plurals.history_import_copies,
                    summary.copiesAdded.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                    summary.copiesAdded
                ),
                pluralStringResource(
                    R.plurals.history_import_created,
                    summary.cardsCreated,
                    summary.cardsCreated
                ),
                pluralStringResource(
                    R.plurals.history_import_updated,
                    summary.cardsUpdated,
                    summary.cardsUpdated
                )
            ),
            style = MaterialTheme.typography.titleSmall
        )
        if (summary.unrecognized > 0) {
            Text(
                text = pluralStringResource(
                    R.plurals.history_import_unrecognized,
                    summary.unrecognized,
                    summary.unrecognized
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// « 151 · 133/165 »: the extension and the number printed on the card, whichever the server gave, with the
// printed total the app counts once it is known.
@Composable
private fun cardLine(card: HistoryCard): String? = when {
    card.setName != null && card.number != null ->
        stringResource(
            R.string.history_card_line,
            card.setName,
            printedNumber(card.setName, card.number) ?: card.number
        )

    card.setName != null -> card.setName

    card.number != null -> stringResource(R.string.history_card_number, card.number)

    else -> null
}

// « +2 exemplaires » or « −1 exemplaire »: the sign is in the text, the color never carries it.
@Composable
private fun variationText(delta: Int): String = if (delta >= 0) {
    pluralStringResource(R.plurals.history_gain, delta, delta)
} else {
    pluralStringResource(R.plurals.history_loss, -delta, -delta)
}

/** The date and time of an event in the language and the time zone of the phone. */
fun formatEventDate(at: Instant, locale: Locale, zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .withZone(zone)
        .format(at)

private fun typeLabel(type: HistoryType): Int = when (type) {
    HistoryType.ACQUISITION -> R.string.history_type_acquisition
    HistoryType.REMOVAL -> R.string.history_type_removal
    HistoryType.CORRECTION -> R.string.history_type_correction
    HistoryType.IMPORT -> R.string.history_type_import
}

private fun orderLabel(order: HistoryOrder): Int = when (order) {
    HistoryOrder.NEWEST_FIRST -> R.string.history_order_newest
    HistoryOrder.OLDEST_FIRST -> R.string.history_order_oldest
}

private fun movementLabel(kind: MovementKind): Int = when (kind) {
    MovementKind.ACQUISITION -> R.string.history_type_acquisition
    MovementKind.REMOVAL -> R.string.history_type_removal
    MovementKind.CORRECTION -> R.string.history_type_correction
}

private const val PREFETCH_DISTANCE = 3

@Preview(showBackground = true)
@Suppress("MagicNumber") // Sample data of the preview.
@Composable
private fun HistoryScreenPreview() {
    PokeLedgerTheme {
        HistoryScreen(
            state = HistoryUiState(
                isLoading = false,
                events = listOf(
                    ImportEvent(
                        3,
                        Instant.parse("2026-11-10T19:04:12Z"),
                        ImportSummary(214, 160, 40, 3)
                    ),
                    CardMovement(
                        2,
                        Instant.parse("2026-11-10T14:22:05Z"),
                        MovementKind.ACQUISITION,
                        HistoryCard("sv3pt5-133", "Eevee", "151", "133"),
                        Finish.HOLO,
                        null,
                        2
                    )
                )
            ),
            actions = HistoryActions()
        )
    }
}
