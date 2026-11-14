@file:Suppress("TooManyFunctions") // One screen: a function per part of it.

package ca.cstjean.pokeledger.ui.binders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.binders.BinderEntry
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.binders.LineageCoverage
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.common.BusyLabel
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.cardReference
import ca.cstjean.pokeledger.ui.common.finishLabel
import ca.cstjean.pokeledger.ui.common.rememberSystemBack
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import kotlinx.coroutines.delay

/** Test tags of one binder. */
object BinderDetailTags {
    const val LOADING = "binder_loading"
    const val ERROR = "binder_error"
    const val RETRY = "binder_retry"
    const val NOT_FOUND = "binder_not_found"
    const val EMPTY = "binder_empty"
    const val LIST = "binder_list"
    const val COVERAGE = "binder_coverage"
    const val EDIT = "binder_edit"
    const val EDIT_HINT = "binder_edit_hint"
    const val SAVE = "binder_save"
    const val CANCEL = "binder_cancel"
    const val NOTICE = "binder_notice"
    const val ORDER_ERROR = "binder_order_error"
    const val REMOVE_DIALOG = "binder_remove_dialog"
    const val REMOVE_CONFIRM = "binder_remove_confirm"
    const val REMOVE_CANCEL = "binder_remove_cancel"
    const val REMOVE_ERROR = "binder_remove_error"
    const val DISCARD_DIALOG = "binder_discard_dialog"
    const val DISCARD_CONFIRM = "binder_discard_confirm"
    const val DISCARD_KEEP = "binder_discard_keep"

    fun sort(sort: BinderSort) = "binder_sort_${sort.apiValue}"

    fun entry(id: String) = "binder_entry_$id"

    fun remove(id: String) = "binder_remove_$id"

    fun handle(id: String) = "binder_handle_$id"
}

/** Callbacks of [BinderDetailScreen], grouped so the screen stays independent from the ViewModel. */
data class BinderDetailActions(
    val onRetry: () -> Unit = {},
    val onOpenCard: (CatalogCard) -> Unit = {},
    val onSort: (BinderSort) -> Unit = {},
    val onStartEditing: () -> Unit = {},
    val onMove: (from: Int, to: Int) -> Unit = { _, _ -> },
    val onSave: () -> Unit = {},
    val onCancelEditing: () -> Unit = {},
    val onKeepEditing: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onAskRemove: (BinderEntry) -> Unit = {},
    val onConfirmRemove: () -> Unit = {},
    val onCancelRemove: () -> Unit = {}
)

/** One binder bound to [BinderDetailViewModel]; the caller calls `open(id)` when it shows it. */
@Composable
fun BinderDetailRoute(viewModel: BinderDetailViewModel, onOpenCard: (CatalogCard) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    BinderDetailScreen(
        state = state,
        actions = BinderDetailActions(
            onRetry = viewModel::retry,
            onOpenCard = onOpenCard,
            onSort = viewModel::selectSort,
            onStartEditing = viewModel::startEditing,
            onMove = viewModel::move,
            onSave = viewModel::saveOrder,
            onCancelEditing = viewModel::cancelEditing,
            onKeepEditing = viewModel::keepEditing,
            onDiscard = viewModel::discardChanges,
            onAskRemove = viewModel::askRemove,
            onConfirmRemove = viewModel::confirmRemove,
            onCancelRemove = viewModel::cancelRemove
        )
    )
}

@Composable
fun BinderDetailScreen(
    state: BinderDetailUiState,
    actions: BinderDetailActions,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenTitle(
            state.name.ifEmpty { stringResource(R.string.binder_title_fallback) },
            onBack = rememberSystemBack()
        )
        if (state.isLoading && state.entries.isNotEmpty()) {
            LoadingLine(stringResource(R.string.binder_loading), BinderDetailTags.LOADING)
        }
        val failure = state.failure
        when {
            state.notFound -> InfoPanel(
                title = stringResource(R.string.binder_not_found_title),
                message = stringResource(R.string.binder_not_found_message),
                tag = BinderDetailTags.NOT_FOUND
            )

            state.isLoading && state.entries.isEmpty() ->
                LoadingLine(stringResource(R.string.binder_loading), BinderDetailTags.LOADING)

            state.entries.isEmpty() && failure != null -> FailureWithRetry(
                failure,
                actions.onRetry,
                BinderDetailTags.ERROR,
                BinderDetailTags.RETRY
            )

            else -> BinderContent(state, actions)
        }
    }
    state.pendingRemove?.let { RemoveEntryDialog(it, state, actions) }
    if (state.askDiscard) DiscardDialog(actions)
}

@Composable
private fun BinderContent(state: BinderDetailUiState, actions: BinderDetailActions) {
    Column(modifier = Modifier.fillMaxSize()) {
        SortRow(state, actions)
        if (state.sort == BinderSort.LINEAGE) state.coverage?.let { CoverageNote(it) }
        EditBar(state, actions)
        Messages(state)
        if (state.shown.isEmpty()) {
            InfoPanel(
                title = stringResource(R.string.binder_empty_title),
                message = stringResource(R.string.binder_empty_message),
                tag = BinderDetailTags.EMPTY
            )
        } else {
            if (state.isEditing) EntryList(state, actions) else EntryPages(state, actions)
        }
    }
}

// « Mon ordre », then the views (Numéro, Lignée, Nom, Extension, Rareté, Finition, N° Pokédex): they never
// change the saved order. The row slides sideways: all of them on one line.
@Composable
private fun SortRow(state: BinderDetailUiState, actions: BinderDetailActions) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BinderSort.entries.forEach { sort ->
            FilterChip(
                selected = sort == state.shownSort,
                onClick = { actions.onSort(sort) },
                enabled = !state.isEditing && !state.isSaving,
                label = { Text(stringResource(sortLabel(sort))) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag(BinderDetailTags.sort(sort))
            )
        }
    }
}

// The lineage sort says how far the data goes: nothing is presented as known without data (RM-BND-06).
@Composable
private fun CoverageNote(coverage: LineageCoverage) {
    Text(
        text = stringResource(R.string.binder_lineage_coverage, coverage.known, coverage.total),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(BinderDetailTags.COVERAGE)
    )
}

@Composable
private fun EditBar(state: BinderDetailUiState, actions: BinderDetailActions) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            state.isEditing -> {
                Text(
                    text = stringResource(R.string.binder_edit_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag(BinderDetailTags.EDIT_HINT)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryPill(
                        onClick = actions.onSave,
                        enabled = !state.isSaving,
                        modifier = Modifier.testTag(BinderDetailTags.SAVE)
                    ) {
                        BusyLabel(
                            stringResource(
                                if (state.isSaving) {
                                    R.string.binder_saving
                                } else {
                                    R.string.binder_save_order
                                }
                            ),
                            busy = state.isSaving
                        )
                    }
                    SecondaryPill(
                        onClick = actions.onCancelEditing,
                        enabled = !state.isSaving,
                        modifier = Modifier.testTag(BinderDetailTags.CANCEL)
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }

            state.sort == BinderSort.CUSTOM && state.entries.size > 1 -> SecondaryPill(
                onClick = actions.onStartEditing,
                modifier = Modifier.testTag(BinderDetailTags.EDIT)
            ) {
                Text(stringResource(R.string.binder_edit_placement))
            }
        }
    }
}

@Composable
private fun Messages(state: BinderDetailUiState) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        state.notice?.let {
            Text(
                text = stringResource(noticeMessage(it)),
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .testTag(BinderDetailTags.NOTICE)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        state.orderError?.let {
            ErrorBanner(
                text = stringResource(orderErrorMessage(it)),
                modifier = Modifier.testTag(BinderDetailTags.ORDER_ERROR)
            )
        }
        state.failure?.let {
            if (state.entries.isNotEmpty()) ErrorBanner(stringResource(requestFailureMessage(it)))
        }
    }
}

@Composable
private fun EntryList(state: BinderDetailUiState, actions: BinderDetailActions) {
    val listState = rememberLazyListState()
    val reorder = remember(listState) { ReorderState(listState, actions.onMove) }
    // Near an edge of the list, a dragged row scrolls it, so a card can travel far in one gesture.
    LaunchedEffect(reorder) {
        while (true) {
            val step = reorder.edgeScroll()
            if (step != 0f) reorder.scrolled(listState.scrollBy(step))
            delay(SCROLL_INTERVAL_MILLIS)
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag(BinderDetailTags.LIST),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(state.shown, key = { _, entry -> entry.id }) { index, entry ->
            val dragged = reorder.draggedKey == entry.id
            EntryRow(
                entry = entry,
                row = RowState(index, state.shown.size, state.isEditing),
                reorder = reorder,
                actions = actions,
                modifier = if (dragged) {
                    Modifier.zIndex(1f).graphicsLayer { translationY = reorder.offsetY }
                } else {
                    Modifier.animateItem()
                }
            )
        }
    }
}

/** Where a row is in the list, and whether the placement is being edited. */
private data class RowState(val index: Int, val count: Int, val editing: Boolean)

@Composable
private fun EntryRow(
    entry: BinderEntry,
    row: RowState,
    reorder: ReorderState,
    actions: BinderDetailActions,
    modifier: Modifier = Modifier
) {
    val card = entry.possession.card
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag(BinderDetailTags.entry(entry.id))
            .moveActions(row, actions.onMove)
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (row.editing) Modifier else Modifier.clickable { actions.onOpenCard(card) }
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CardImage(
                imageUrl = card.imageUrl,
                cardName = card.name,
                modifier = Modifier.width(44.dp),
                finish = entry.possession.finish,
                photoUrl = entry.possession.photoUrl
            )
            EntryTexts(entry, Modifier.weight(1f))
            if (row.editing) {
                DragHandle(entry.id, reorder)
            } else {
                TextButton(
                    onClick = { actions.onAskRemove(entry) },
                    modifier = Modifier.testTag(BinderDetailTags.remove(entry.id))
                ) {
                    Text(
                        text = stringResource(R.string.binder_remove),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

// The cards also move without a gesture: a screen reader offers « Monter » and « Descendre ».
@Composable
private fun Modifier.moveActions(row: RowState, onMove: (Int, Int) -> Unit): Modifier {
    val up = stringResource(R.string.binder_move_up)
    val down = stringResource(R.string.binder_move_down)
    return semantics {
        if (row.editing) {
            customActions = listOf(
                CustomAccessibilityAction(up) {
                    onMove(row.index, row.index - 1)
                    row.index > 0
                },
                CustomAccessibilityAction(down) {
                    onMove(row.index, row.index + 1)
                    row.index < row.count - 1
                }
            )
        }
    }
}

@Composable
private fun EntryTexts(entry: BinderEntry, modifier: Modifier = Modifier) {
    val card = entry.possession.card
    Column(modifier = modifier) {
        Text(
            text = card.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = cardReference(card),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(
                R.string.owned_finish_count,
                stringResource(finishLabel(entry.possession.finish)),
                entry.possession.quantity
            ),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

// Pressing the handle and sliding moves the card; the rest of the row still scrolls the list.
@Composable
private fun DragHandle(id: String, reorder: ReorderState) {
    val label = stringResource(R.string.binder_drag_handle)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(HANDLE_SIZE.dp)
            .testTag(BinderDetailTags.handle(id))
            .semantics { contentDescription = label }
            .pointerInput(id) {
                detectDragGestures(
                    onDragStart = { reorder.start(id) },
                    onDrag = { change, amount ->
                        change.consume()
                        reorder.drag(amount.y)
                    },
                    onDragEnd = reorder::stop,
                    onDragCancel = reorder::stop
                )
            }
    ) {
        Text(text = "≡", fontSize = HANDLE_GLYPH_SP.sp, color = MaterialTheme.colorScheme.secondary)
    }
}

/** Asks before taking a card out of the binder, and says it stays in the inventory. */
@Composable
private fun RemoveEntryDialog(
    entry: BinderEntry,
    state: BinderDetailUiState,
    actions: BinderDetailActions
) {
    AlertDialog(
        onDismissRequest = actions.onCancelRemove,
        modifier = Modifier.testTag(BinderDetailTags.REMOVE_DIALOG),
        title = { Text(stringResource(R.string.binder_remove_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(
                        R.string.binder_remove_message,
                        entry.possession.card.name,
                        state.name
                    )
                )
                state.removeFailure?.let {
                    Column(modifier = Modifier.testTag(BinderDetailTags.REMOVE_ERROR)) {
                        ErrorBanner(stringResource(requestFailureMessage(it)))
                    }
                }
            }
        },
        confirmButton = {
            PrimaryPill(
                onClick = actions.onConfirmRemove,
                enabled = !state.isRemoving,
                modifier = Modifier.testTag(BinderDetailTags.REMOVE_CONFIRM)
            ) {
                BusyLabel(
                    stringResource(
                        if (state.isRemoving) {
                            R.string.binder_removing
                        } else {
                            R.string.binder_remove_confirm
                        }
                    ),
                    busy = state.isRemoving
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = actions.onCancelRemove,
                enabled = !state.isRemoving,
                modifier = Modifier.testTag(BinderDetailTags.REMOVE_CANCEL)
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

/** Cancelling a placement with moves not saved asks first. */
@Composable
private fun DiscardDialog(actions: BinderDetailActions) {
    AlertDialog(
        onDismissRequest = actions.onKeepEditing,
        modifier = Modifier.testTag(BinderDetailTags.DISCARD_DIALOG),
        title = { Text(stringResource(R.string.binder_discard_title)) },
        text = { Text(stringResource(R.string.binder_discard_message)) },
        confirmButton = {
            PrimaryPill(
                onClick = actions.onDiscard,
                modifier = Modifier.testTag(BinderDetailTags.DISCARD_CONFIRM)
            ) {
                Text(stringResource(R.string.binder_discard_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = actions.onKeepEditing,
                modifier = Modifier.testTag(BinderDetailTags.DISCARD_KEEP)
            ) {
                Text(stringResource(R.string.binder_discard_keep))
            }
        }
    )
}

private const val SCROLL_INTERVAL_MILLIS = 16L
private const val HANDLE_SIZE = 48
private const val HANDLE_GLYPH_SP = 28

private val previewCard = CatalogCard(
    id = "sv3pt5-133",
    name = "Eevee",
    collectorNumber = "133/165",
    setName = "151",
    category = CardCategory.POKEMON,
    rarity = "Common",
    availableFinishes = Finish.entries,
    isLocal = false
)

@Preview(showBackground = true)
@Composable
private fun BinderDetailScreenPreview() {
    PokeLedgerTheme {
        BinderDetailScreen(
            state = BinderDetailUiState(
                binderId = "1",
                name = "Famille Évoli",
                entries = listOf(
                    BinderEntry("e1", Possession("p1", previewCard, Finish.HOLO, 1), 1),
                    BinderEntry("e2", Possession("p2", previewCard, Finish.NORMAL, 2), 2)
                ),
                isLoading = false
            ),
            actions = BinderDetailActions()
        )
    }
}
