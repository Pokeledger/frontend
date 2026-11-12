package ca.cstjean.pokeledger.ui.goals

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.goals.GoalResult
import ca.cstjean.pokeledger.domain.goals.OwnedPhotos
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h900dp")
class GoalDetailRouteTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun openingAnotherGoal_neverShowsTheOneBefore() {
        val repository = FakeGoalRepository().apply {
            getResult = GoalResult.Success(goal(id = "g1", name = "Famille Évoli"))
        }
        val viewModel =
            GoalDetailViewModel(
                repository,
                OwnedPhotos(FakeInventoryRepository(), InventoryChanges())
            )
        var shown by mutableStateOf("g1")
        composeRule.setContent {
            PokeLedgerTheme {
                GoalDetailRoute(viewModel = viewModel, goalId = shown, onEdit = {}, onOpenCard = {})
            }
        }
        composeRule.runOnIdle { viewModel.open("g1") }
        composeRule.onNodeWithText("Famille Évoli").assertIsDisplayed()

        // The page of g2, before its ViewModel was asked for it: loading, not the goal of before.
        composeRule.runOnIdle { shown = "g2" }

        composeRule.onNodeWithTag(GoalDetailTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithText("Famille Évoli").assertDoesNotExist()
    }
}
