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
import ca.cstjean.pokeledger.ui.goals.GoalEditorRoute
import ca.cstjean.pokeledger.ui.goals.GoalsRoute
import ca.cstjean.pokeledger.ui.home.HomeScreen
import ca.cstjean.pokeledger.ui.inventory.InventoryRoute
import java.util.UUID

private enum class PrivateScreen { HOME, INVENTORY, ADD_CARD, CATALOGUE, GOALS, GOAL_EDITOR }

/**
 * Minimal navigation between the private screens that exist, without a navigation library: the home,
 * the catalogue, the inventory, the add-a-card flow and the goals. From the home, "back" leaves the app
 * (see [AppRoot]).
 */
@Composable
@Suppress("LongMethod") // A flat routing table: one branch per screen.
fun PrivateNavigation(user: SessionUser, onSignOut: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf(PrivateScreen.HOME) }
    // Each visit to the add-card flow gets its own ViewModel, so it always starts from a blank search.
    var addFlow by rememberSaveable { mutableIntStateOf(0) }
    var catalogueVisit by rememberSaveable { mutableStateOf("") }
    // Same for the goal form; null means a new goal. The list announces a save only once it is confirmed.
    var editorVisit by rememberSaveable { mutableIntStateOf(0) }
    var editedGoal by rememberSaveable { mutableStateOf<String?>(null) }
    var goalSaved by rememberSaveable { mutableStateOf(false) }
    BackHandler(
        enabled = screen == PrivateScreen.INVENTORY ||
            screen == PrivateScreen.CATALOGUE ||
            screen == PrivateScreen.GOALS
    ) { screen = PrivateScreen.HOME }
    BackHandler(enabled = screen == PrivateScreen.GOAL_EDITOR) {
        goalSaved = false
        screen = PrivateScreen.GOALS
    }
    when (screen) {
        PrivateScreen.HOME -> HomeScreen(
            user = user,
            onSignOut = onSignOut,
            onOpenInventory = { screen = PrivateScreen.INVENTORY },
            onOpenCatalogue = {
                catalogueVisit = UUID.randomUUID().toString()
                screen = PrivateScreen.CATALOGUE
            },
            onOpenGoals = {
                goalSaved = false
                screen = PrivateScreen.GOALS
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

        PrivateScreen.GOALS -> GoalsRoute(
            saved = goalSaved,
            onCreate = {
                editorVisit++
                editedGoal = null
                goalSaved = false
                screen = PrivateScreen.GOAL_EDITOR
            },
            onEdit = {
                editorVisit++
                editedGoal = it.id
                goalSaved = false
                screen = PrivateScreen.GOAL_EDITOR
            }
        )

        PrivateScreen.GOAL_EDITOR -> GoalEditorRoute(
            editorKey = editorVisit,
            goalId = editedGoal,
            onClose = {
                goalSaved = false
                screen = PrivateScreen.GOALS
            },
            onSaved = {
                goalSaved = true
                screen = PrivateScreen.GOALS
            }
        )
    }
}
