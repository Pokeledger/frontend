@file:Suppress("MatchingDeclarationName") // The copy grid, its tiles and their actions.

package ca.cstjean.pokeledger.ui.card

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.FinishBadge
import ca.cstjean.pokeledger.ui.common.finishLabel

/** What a copy tile can do: the photo menu, the inventory choice, the edition and the removal. */
internal class CopyActions(
    val detail: CardDetailActions,
    val photo: CardPhotoSectionState,
    val enabled: Boolean
)

/**
 * « Mes exemplaires » (P2A26E1-147): one tile per finish owned, two per screen, sliding sideways, each with
 * its own picture: the user's photo of that copy, or the picture of the card with the shine of its finish.
 * With two copies or more, one of them is chosen to show the card in the inventory.
 */
@Composable
internal fun CopyGrid(owned: OwnedCard, actions: CopyActions) {
    val shown = owned.cover ?: owned.possessions.firstOrNull { it.finish == owned.showcaseFinish }
    Text(
        text = stringResource(R.string.card_copies_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp).semantics { heading() }
    )
    // Two tiles per screen; from three copies on, the next one peeks out and the row slides sideways.
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val peek = if (owned.possessions.size > COLUMNS) NEXT_TILE_PEEK.dp else 0.dp
        val tileWidth = (maxWidth - TILE_SPACING.dp * (COLUMNS - 1) - peek) / COLUMNS
        Row(
            horizontalArrangement = Arrangement.spacedBy(TILE_SPACING.dp),
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .testTag(CardDetailTags.COPIES)
        ) {
            owned.possessions.forEach { possession ->
                CopyTile(
                    owned = owned,
                    possession = possession,
                    shownInInventory = possession.id == shown?.id,
                    actions = actions,
                    modifier = Modifier.width(tileWidth)
                )
            }
        }
    }
}

@Composable
@Suppress("LongMethod") // The tile: its picture, its finish, then each of its actions.
private fun CopyTile(
    owned: OwnedCard,
    possession: Possession,
    shownInInventory: Boolean,
    actions: CopyActions,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.testTag(CardDetailTags.copy(possession.id))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(8.dp)
        ) {
            CardImage(
                imageUrl = owned.card.imageUrl,
                cardName = owned.card.name,
                finish = possession.finish,
                photoUrl = possession.photoUrl,
                modifier = Modifier.width(TILE_IMAGE_WIDTH.dp)
            )
            Text(
                text = stringResource(
                    if (possession.photoUrl !=
                        null
                    ) {
                        R.string.card_copy_mine
                    } else {
                        R.string.card_copy_original
                    }
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FinishBadge(
                finish = possession.finish,
                text = stringResource(
                    R.string.owned_finish_count,
                    stringResource(finishLabel(possession.finish)),
                    possession.quantity
                )
            )
            if (owned.possessions.size > 1) {
                InventoryChoice(possession, shownInInventory, actions)
            }
            TileButton(
                text = stringResource(
                    if (possession.photoUrl !=
                        null
                    ) {
                        R.string.card_photo_change
                    } else {
                        R.string.card_photo_add
                    }
                ),
                onClick = { actions.photo.actions.onChoose(possession) },
                enabled = actions.enabled,
                tag = CardDetailTags.photo(possession.id)
            )
            TileButton(
                text = stringResource(R.string.inventory_edit),
                onClick = { actions.detail.onEdit(possession) },
                enabled = true,
                tag = CardDetailTags.changeFinish(possession.id)
            )
            TileButton(
                text = stringResource(R.string.inventory_remove),
                onClick = { actions.detail.onRemove(possession) },
                enabled = true,
                tag = CardDetailTags.remove(possession.id),
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

// « Dans l'inventaire »: one radio per copy; the one checked shows the card in the inventory.
@Composable
private fun InventoryChoice(possession: Possession, selected: Boolean, actions: CopyActions) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                enabled = actions.enabled && !selected,
                role = Role.RadioButton,
                onClick = { actions.photo.actions.onShowInInventory(possession) }
            )
            .testTag(CardDetailTags.cover(possession.id))
    ) {
        RadioButton(selected = selected, onClick = null, enabled = actions.enabled)
        Text(
            text = stringResource(R.string.card_copy_cover),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

@Composable
private fun TileButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    tag: String,
    color: Color = MaterialTheme.colorScheme.secondary
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        // A disabled button looks disabled: its colour is not forced over the greyed one.
        Text(
            text = text,
            color = if (enabled) {
                color
            } else {
                MaterialTheme.colorScheme.onSurface.copy(
                    alpha = DISABLED_ALPHA
                )
            },
            textAlign = TextAlign.Center
        )
    }
}

private const val COLUMNS = 2
private const val TILE_SPACING = 12
private const val NEXT_TILE_PEEK = 32
private const val TILE_IMAGE_WIDTH = 120
private const val DISABLED_ALPHA = 0.38f
