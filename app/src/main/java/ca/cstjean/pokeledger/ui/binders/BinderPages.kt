package ca.cstjean.pokeledger.ui.binders

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.binders.BinderEntry
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.finishLabel

/**
 * The cards of a binder as its pages (P2A26E1-152): three pockets per line, each with the picture of the card,
 * its name and the copies placed. Pressing a pocket opens the card; « ✕ » takes it out of the binder (after a
 * confirmation). Editing the placement switches to the list with its handles.
 */
@Composable
internal fun EntryPages(state: BinderDetailUiState, actions: BinderDetailActions) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(POCKETS_PER_LINE),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag(BinderDetailTags.LIST)
    ) {
        items(state.shown, key = { it.id }) { entry ->
            Pocket(entry, actions, Modifier.animateItem())
        }
    }
}

@Composable
private fun Pocket(
    entry: BinderEntry,
    actions: BinderDetailActions,
    modifier: Modifier = Modifier
) {
    val possession = entry.possession
    val card = possession.card
    Surface(
        onClick = { actions.onOpenCard(card) },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().testTag(BinderDetailTags.entry(entry.id))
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
                RemoveBadge(entry, actions, Modifier.align(Alignment.TopEnd))
            }
            Text(
                text = card.name,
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
    }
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
