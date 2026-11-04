package ca.cstjean.pokeledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.ui.addcard.AddCardRoute
import ca.cstjean.pokeledger.ui.catalogue.CatalogueScreen
import ca.cstjean.pokeledger.ui.home.HomeScreen
import ca.cstjean.pokeledger.ui.inventory.InventoryRoute
import java.util.UUID

private enum class PrivateScreen { HOME, INVENTORY, ADD_CARD, CATALOGUE }

/**
 * Minimal navigation between the private screens that exist, without a navigation library: the home,
 * the catalogue, the inventory and the add-a-card flow. From the home, "back" leaves the app (see [AppRoot]).
 */
@Composable
fun PrivateNavigation(user: SessionUser, onSignOut: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf(PrivateScreen.HOME) }
    // Each visit to the add-card flow gets its own ViewModel, so it always starts from a blank search.
    var addFlow by rememberSaveable { mutableIntStateOf(0) }
    var catalogueVisit by rememberSaveable { mutableStateOf("") }
    BackHandler(
        enabled = screen == PrivateScreen.INVENTORY || screen == PrivateScreen.CATALOGUE
    ) { screen = PrivateScreen.HOME }
    when (screen) {
        PrivateScreen.HOME -> HomeScreen(
            user = user,
            onSignOut = onSignOut,
            onOpenInventory = { screen = PrivateScreen.INVENTORY },
            onOpenCatalogue = {
                catalogueVisit = UUID.randomUUID().toString()
                screen = PrivateScreen.CATALOGUE
            }
        )

        PrivateScreen.CATALOGUE -> CatalogueScreen(visitId = catalogueVisit)

        PrivateScreen.INVENTORY -> InventoryRoute(
            onAdd = {
                addFlow++
                screen = PrivateScreen.ADD_CARD
            }
        )

        PrivateScreen.ADD_CARD -> AddCardRoute(
            flowId = addFlow,
            onClose = { screen = PrivateScreen.INVENTORY },
            onAdded = { screen = PrivateScreen.INVENTORY }
        )
    }
}
