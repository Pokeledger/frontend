package ca.cstjean.pokeledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.ui.addcard.AddCardRoute
import ca.cstjean.pokeledger.ui.addcard.AddCardStart
import ca.cstjean.pokeledger.ui.home.HomeScreen
import ca.cstjean.pokeledger.ui.inventory.InventoryRoute
import ca.cstjean.pokeledger.ui.scan.ScanRoute

private enum class PrivateScreen { HOME, INVENTORY, ADD_CARD, SCAN }

/**
 * Minimal navigation between the private screens that exist, without a navigation library: the home,
 * the inventory, the scan of a card and the add-a-card flow. From the home, "back" leaves the app
 * (see [AppRoot]).
 */
@Composable
fun PrivateNavigation(user: SessionUser, onSignOut: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf(PrivateScreen.HOME) }
    // Each visit to the add-card flow or to the scan gets its own ViewModel, so it always starts
    // blank. Coming back from the add flow to the scan keeps the same one, and so the candidates.
    var addFlow by rememberSaveable { mutableIntStateOf(0) }
    var scanFlow by rememberSaveable { mutableIntStateOf(0) }
    // Where "back" goes from the scan and from the add flow.
    var scanOrigin by rememberSaveable { mutableStateOf(PrivateScreen.HOME) }
    var addOrigin by rememberSaveable { mutableStateOf(PrivateScreen.INVENTORY) }
    // What the scan hands to the add flow. Lost with the process: the add flow then starts blank.
    var start by remember { mutableStateOf(AddCardStart()) }

    fun openScan(from: PrivateScreen) {
        scanFlow++
        scanOrigin = from
        screen = PrivateScreen.SCAN
    }

    fun openAddFlow(from: PrivateScreen, card: CatalogCard?, query: String) {
        addFlow++
        addOrigin = from
        start = AddCardStart(card, query)
        screen = PrivateScreen.ADD_CARD
    }

    BackHandler(enabled = screen == PrivateScreen.INVENTORY) { screen = PrivateScreen.HOME }
    when (screen) {
        PrivateScreen.HOME -> HomeScreen(
            user = user,
            onSignOut = onSignOut,
            onOpenInventory = { screen = PrivateScreen.INVENTORY },
            onScan = { openScan(PrivateScreen.HOME) }
        )

        PrivateScreen.INVENTORY -> InventoryRoute(
            onAdd = { openAddFlow(PrivateScreen.INVENTORY, null, "") },
            onScan = { openScan(PrivateScreen.INVENTORY) }
        )

        PrivateScreen.SCAN -> ScanRoute(
            flowId = scanFlow,
            onClose = { screen = scanOrigin },
            onPick = { card -> openAddFlow(PrivateScreen.SCAN, card, "") },
            onManualSearch = { name -> openAddFlow(PrivateScreen.SCAN, null, name) }
        )

        PrivateScreen.ADD_CARD -> AddCardRoute(
            flowId = addFlow,
            onClose = { screen = addOrigin },
            onAdded = { screen = PrivateScreen.INVENTORY },
            start = start
        )
    }
}
