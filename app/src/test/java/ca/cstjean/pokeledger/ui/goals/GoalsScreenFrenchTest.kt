package ca.cstjean.pokeledger.ui.goals

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import ca.cstjean.pokeledger.domain.goals.GoalSummary
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The goals list on a French phone, the only language shipped: in French, 0 and 1 are singular, which is
 * not what [GoalsScreenTest] (an English device) sees.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w411dp-h2000dp")
class GoalsScreenFrenchTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(vararg goals: GoalSummary) {
        composeRule.setContent {
            PokeLedgerTheme {
                GoalsScreen(
                    state = GoalsUiState(
                        goals = goals.toList(),
                        isLoading = false,
                        missing = emptyList()
                    ),
                    actions = GoalsActions()
                )
            }
        }
    }

    @Test
    fun zeroAndOne_areSingular_manyArePlural() {
        show(
            summary("a", "Zéro", GoalKind.CUSTOM, count = 3),
            summary("b", "Une", GoalKind.CUSTOM, count = 9, completed = 1),
            summary("c", "Six", GoalKind.CUSTOM, count = 9, completed = 6)
        )

        composeRule.onNodeWithText("Sélection personnelle · 0 carte sur 3").assertExists()
        composeRule.onNodeWithText("Sélection personnelle · 1 carte sur 9").assertExists()
        composeRule.onNodeWithText("Sélection personnelle · 6 cartes sur 9").assertExists()
    }

    @Test
    fun theCopiesAndTheMissingSecretCopies_agreeInFrench() {
        val goal = summary("d", "151", GoalKind.SET, setName = "151", count = 11, completed = 0)
            .copy(
                progress = GoalProgress(0, 1, acquired = 0, target = 1, missing = 1),
                secretProgress = GoalProgress(1, 2, acquired = 2, target = 2, missing = 0)
            )
        val several = summary("e", "Évoli", GoalKind.CUSTOM, count = 3)
            .copy(progress = GoalProgress(1, 3, acquired = 4, target = 7, missing = 3))
        show(goal, several)

        composeRule.onNodeWithTag(GoalsTags.copies("d"), useUnmergedTree = true)
            .assertTextEquals("0 sur 1 exemplaire · manque 1")
        // Zero missing is singular in French.
        composeRule.onNodeWithTag(GoalsTags.secret("d"), useUnmergedTree = true)
            .assertTextEquals("Cartes secrètes : 1 sur 2 · 0 exemplaire manquant")
        composeRule.onNodeWithTag(GoalsTags.copies("e"), useUnmergedTree = true)
            .assertTextEquals("4 sur 7 exemplaires · manque 3")
    }
}
