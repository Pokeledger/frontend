package ca.cstjean.pokeledger.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import ca.cstjean.pokeledger.ui.addcard.AddCardRoute
import ca.cstjean.pokeledger.ui.inventory.InventoryRoute
import ca.cstjean.pokeledger.ui.register.RegisterRoute

private enum class AppScreen { REGISTER, INVENTORY, ADD_CARD }

/**
 * Minimal navigation between the screens that exist. There is no sign-in yet: the sign-up leads to the
 * inventory, and the sign-in story (P2A26E1-68) will add the session and the bottom navigation bar.
 */
@Composable
fun AppNavigation() {
    var screen by rememberSaveable { mutableStateOf(AppScreen.REGISTER) }
    // Each visit to the add-card flow gets its own ViewModel, so it always starts from a blank search.
    var addFlow by rememberSaveable { mutableIntStateOf(0) }
    when (screen) {
        AppScreen.REGISTER -> RegisterRoute(onRegistered = { screen = AppScreen.INVENTORY })

        AppScreen.INVENTORY -> InventoryRoute(
            onAdd = {
                addFlow++
                screen = AppScreen.ADD_CARD
            }
        )

        AppScreen.ADD_CARD -> AddCardRoute(
            flowId = addFlow,
            onClose = { screen = AppScreen.INVENTORY },
            onAdded = { screen = AppScreen.INVENTORY }
        )
    }
}
