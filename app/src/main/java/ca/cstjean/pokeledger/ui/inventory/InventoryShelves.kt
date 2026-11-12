package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.SetShelf
import ca.cstjean.pokeledger.ui.common.CardTile
import ca.cstjean.pokeledger.ui.common.ownedSummary

/** How much of a row each card takes: three cards are in view, with the edge of the fourth as a hint. */
private const val CARD_WIDTH_FRACTION = 0.3f

/** A card of the inventory: its picture, its name and what is owned of it, opening its detail. */
@Composable
internal fun OwnedTile(
    owned: OwnedCard,
    onOpenCard: (OwnedCard) -> Unit,
    modifier: Modifier = Modifier
) {
    CardTile(
        card = owned.card,
        subtitle = ownedSummary(owned),
        onClick = { onOpenCard(owned) },
        tag = InventoryTags.card(owned.card.id),
        modifier = modifier,
        finishes = owned.finishes,
        shine = owned.showcaseFinish,
        photoUrl = owned.photoUrl
    )
}

/**
 * « Par extension »: one row per extension, with three cards in view; sliding the row shows the others. A page
 * of extensions is read at a time; the name of an extension opens all its cards. The rows sit in the grid of
 * [PullToRefreshList], under the search and the filters.
 */
@Composable
internal fun ShelfRow(shelf: SetShelf, actions: CollectionListActions) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ShelfHeader(shelf, onOpen = { actions.onOpenSet(shelf) })
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().testTag(InventoryTags.shelf(shelf.key))
        ) {
            items(shelf.cards, key = { it.card.id }) { owned ->
                OwnedTile(
                    owned = owned,
                    onOpenCard = actions.onOpenCard,
                    modifier = Modifier.fillParentMaxWidth(CARD_WIDTH_FRACTION)
                )
            }
            if (shelf.hasMore) {
                item(key = "see-all") {
                    SeeAllTile(
                        shelf = shelf,
                        onOpen = { actions.onOpenSet(shelf) },
                        modifier = Modifier.fillParentMaxWidth(CARD_WIDTH_FRACTION)
                    )
                }
            }
        }
    }
}

// The name of the extension and how many cards the account owns of it; pressing it opens them all.
@Composable
private fun ShelfHeader(shelf: SetShelf, onOpen: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag(InventoryTags.header(shelf.key))
    ) {
        Text(
            text = shelf.setName ?: stringResource(R.string.inventory_set_personal),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        Text(
            text = pluralStringResource(
                R.plurals.inventory_set_card_count,
                shelf.cardCount,
                shelf.cardCount
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "  ›",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

// The last tile of a long row: the extension holds more cards than the row shows.
@Composable
private fun SeeAllTile(shelf: SetShelf, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.testTag(InventoryTags.seeAll(shelf.key))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(R.string.inventory_set_see_all),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = pluralStringResource(
                    R.plurals.inventory_set_card_count,
                    shelf.cardCount,
                    shelf.cardCount
                ),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
