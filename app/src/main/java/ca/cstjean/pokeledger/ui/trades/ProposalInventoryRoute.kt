package ca.cstjean.pokeledger.ui.trades

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.card.CardDetailActions
import ca.cstjean.pokeledger.ui.card.CardDetailScreen
import ca.cstjean.pokeledger.ui.card.CardDetailViewModel
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.inventory.InventoryTab
import ca.cstjean.pokeledger.ui.inventory.InventoryViewModel
import ca.cstjean.pokeledger.ui.inventory.SetInventoryRoute
import ca.cstjean.pokeledger.ui.inventory.SetInventoryViewModel
import ca.cstjean.pokeledger.ui.inventory.actions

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
                    stringResource(R.string.collection_tab_inventory),
                    onBack = picker::close
                )
                InventoryTab(
                    inventoryState,
                    inventory.actions(picker::openCard, picker::openSet),
                    exportStatus = {}
                )
            }
        }
    }
}
