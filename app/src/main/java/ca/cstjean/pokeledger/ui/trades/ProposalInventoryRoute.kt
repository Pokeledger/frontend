package ca.cstjean.pokeledger.ui.trades

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.card.CardDetailActions
import ca.cstjean.pokeledger.ui.card.CardDetailScreen
import ca.cstjean.pokeledger.ui.card.CardDetailViewModel
import ca.cstjean.pokeledger.ui.common.ChipTone
import ca.cstjean.pokeledger.ui.common.HintText
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.StatusChip
import ca.cstjean.pokeledger.ui.inventory.InventoryTab
import ca.cstjean.pokeledger.ui.inventory.InventoryViewModel
import ca.cstjean.pokeledger.ui.inventory.SetInventoryRoute
import ca.cstjean.pokeledger.ui.inventory.SetInventoryViewModel
import ca.cstjean.pokeledger.ui.inventory.actions

// What this inventory is for (choosing cards to give), and how many are already chosen.
@Composable
private fun PickHeader(chosen: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
            .testTag(TradeTags.PICK_HEADER),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HintText(stringResource(R.string.proposal_pick_hint), Modifier.weight(1f))
        if (chosen > 0) {
            StatusChip(
                pluralStringResource(R.plurals.proposal_picked, chosen, chosen),
                tone = ChipTone.POSITIVE
            )
        }
    }
}

/** Reuses inventory browsing and card details while keeping the offer draft open underneath. */
@Composable
internal fun ProposalInventoryRoute(
    picker: ProposalCardsViewModel,
    inventory: InventoryViewModel,
    setInventory: SetInventoryViewModel,
    detail: CardDetailViewModel
) {
    val selection by picker.state.collectAsStateWithLifecycle()
    val inventoryState by inventory.state.collectAsStateWithLifecycle()
    val cardState by detail.state.collectAsStateWithLifecycle()
    BackHandler(onBack = picker::back)
    val card = selection.card
    val shelf = selection.shelf
    when {
        card != null -> {
            LaunchedEffect(card.card.id) { detail.open(card.card.id, card.card) }
            CardDetailScreen(
                cardState,
                CardDetailActions(
                    onAdd = null,
                    onRetry = detail::refresh,
                    onPropose = picker::select
                )
            )
        }

        shelf != null -> {
            LaunchedEffect(shelf.key) { setInventory.open(shelf.key, shelf.setName) }
            SetInventoryRoute(setInventory, onOpenCard = picker::openCard)
        }

        else -> {
            LaunchedEffect(Unit) { inventory.onShown() }
            Column {
                ScreenTitle(
                    stringResource(R.string.proposal_pick_title),
                    onBack = picker::close
                )
                PickHeader(selection.selected.size)
                InventoryTab(
                    inventoryState,
                    inventory.actions(picker::openCard, picker::openSet),
                    exportStatus = {}
                )
            }
        }
    }
}
