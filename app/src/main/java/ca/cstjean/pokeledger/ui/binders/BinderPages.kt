package ca.cstjean.pokeledger.ui.binders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.binders.BinderEntry
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.finishLabel
import kotlinx.coroutines.delay

/**
 * The cards of a binder as its pages (P2A26E1-152): three pockets per line, each with the picture of the card,
 * its name and the copies placed. Pressing a pocket opens the card; « ✕ » takes it out of the binder (after a
 * confirmation). Editing keeps the same three-column grid; a card moves by sliding it from anywhere on it.
 */
@Composable
internal fun EntryPages(state: BinderDetailUiState, actions: BinderDetailActions) {
    val grid = rememberLazyGridState()
    val onMove by rememberUpdatedState(actions.onMove)
    val reorder = remember(grid) { ReorderState(grid) { from, to -> onMove(from, to) } }
    // Saving (or leaving the edit) removes the drag of the cards without cancelling their gesture: the card
    // being dragged is let go here, so it never stays shifted nor keeps scrolling the grid.
    val canDrag = state.isEditing && !state.isSaving
    LaunchedEffect(reorder, canDrag) { if (!canDrag) reorder.stop() }
    LaunchedEffect(reorder) {
        while (true) {
            val step = reorder.edgeScroll()
            if (step != 0f) reorder.scrolled(grid.scrollBy(step))
            delay(SCROLL_INTERVAL_MILLIS)
        }
    }
    LazyVerticalGrid(
        state = grid,
        columns = GridCells.Fixed(POCKETS_PER_LINE),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag(BinderDetailTags.LIST)
    ) {
        itemsIndexed(state.shown, key = { _, entry -> entry.id }) { index, entry ->
            val modifier = if (reorder.draggedKey == entry.id) {
                Modifier.zIndex(1f).graphicsLayer {
                    translationX = reorder.offsetX
                    translationY = reorder.offsetY
                }
            } else {
                Modifier.animateItem()
            }
            Pocket(
                entry,
                actions,
                RowState(
                    index,
                    state.shown.size,
                    state.isEditing,
                    state.isSaving
                ),
                reorder,
                modifier
            )
        }
    }
}

@Composable
private fun Pocket(
    entry: BinderEntry,
    actions: BinderDetailActions,
    row: RowState,
    reorder: ReorderState,
    modifier: Modifier = Modifier
) {
    val possession = entry.possession
    val card = possession.card
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().testTag(
            BinderDetailTags.entry(entry.id)
        ).moveActions(row.copy(editing = row.editing && !row.saving), actions.onMove)
            .then(
                if (row.editing) {
                    Modifier.dragToReorder(entry.id, reorder, enabled = !row.saving)
                } else {
                    Modifier.clickable(enabled = !row.saving) {
                        actions.onOpenCard(card)
                    }
                }
            )
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box {
                CardImage(
                    imageUrl = card.imageUrl,
                    cardName = card.name,
                    finish = possession.finish,
                    photoUrl = possession.photoUrl,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!row.editing) RemoveBadge(entry, actions, Modifier.align(Alignment.TopEnd))
            }
            PocketLabels(entry)
        }
    }
}

@Composable
private fun PocketLabels(entry: BinderEntry) {
    val possession = entry.possession
    Text(
        text = possession.card.name,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
    Text(
        text = stringResource(
            R.string.owned_finish_count,
            stringResource(finishLabel(possession.finish)),
            possession.quantity
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

// A small round « ✕ » over the corner of the picture; 40 dp to touch, the round drawn smaller.
@Composable
private fun RemoveBadge(entry: BinderEntry, actions: BinderDetailActions, modifier: Modifier) {
    val label = stringResource(R.string.binder_remove_card, entry.possession.card.name)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(TOUCH_SIZE)
            .clip(CircleShape)
            .clickable(role = Role.Button) { actions.onAskRemove(entry) }
            .testTag(BinderDetailTags.remove(entry.id))
            .semantics { contentDescription = label }
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = BADGE_ALPHA),
            contentColor = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(BADGE_SIZE)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

private const val POCKETS_PER_LINE = 3
private const val BADGE_ALPHA = 0.9f
private val TOUCH_SIZE = 40.dp
private val BADGE_SIZE = 24.dp

private const val SCROLL_INTERVAL_MILLIS = 16L
