package ca.cstjean.pokeledger.ui.goals

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalSummary
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en-w411dp-h2000dp")
class GoalsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val wishlist = summary("g1", "Ma wishlist", count = 3)
    private val set = summary("g2", "Compléter 151", GoalKind.SET, setName = "151", count = 7)

    private fun show(
        state: GoalsUiState,
        actions: GoalsActions = GoalsActions(),
        dark: Boolean = false
    ) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) { GoalsScreen(state = state, actions = actions) }
        }
    }

    @Test
    fun loading_isAnnounced() {
        show(GoalsUiState(isLoading = true))

        composeRule.onNodeWithTag(GoalsTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithText("Chargement des objectifs…").assertIsDisplayed()
    }

    @Test
    fun empty_invitesToCreateAGoal_andSaysTheInventoryIsUnchanged() {
        show(GoalsUiState(isLoading = false))

        composeRule.onNodeWithTag(GoalsTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Aucun objectif").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Créez une wishlist ou un objectif pour planifier vos acquisitions. " +
                "Ajouter une carte recherchée ne change pas votre inventaire."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.CREATE).assertIsDisplayed()
    }

    @Test
    fun anError_isNotTheEmptyState_andCanBeRetried() {
        var retries = 0
        show(
            GoalsUiState(isLoading = false, failure = RequestFailure.NETWORK),
            GoalsActions(onRetry = { retries++ })
        )

        composeRule.onNodeWithTag(GoalsTags.ERROR).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Impossible de joindre le serveur. Vérifiez votre connexion et réessayez."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.RETRY).performClick()

        assertEquals(1, retries)
        composeRule.onNodeWithTag(GoalsTags.EMPTY).assertDoesNotExist()
    }

    @Test
    fun theGoals_areListedWithTheirKindExtensionAndCardCount() {
        show(GoalsUiState(goals = listOf(wishlist, set), isLoading = false))

        composeRule.onNodeWithTag(GoalsTags.item("g1")).assertIsDisplayed()
        composeRule.onNodeWithText("Ma wishlist").assertIsDisplayed()
        composeRule.onNodeWithText("Cartes recherchées : 3").assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.item("g2")).assertIsDisplayed()
        composeRule.onNodeWithText("Extension : 151").assertIsDisplayed()
        composeRule.onNodeWithText("Cartes recherchées : 7").assertIsDisplayed()
    }

    @Test
    fun aFailedRefresh_keepsTheListAndShowsTheError() {
        show(
            GoalsUiState(
                goals = listOf(wishlist),
                isLoading = false,
                failure = RequestFailure.SERVER
            )
        )

        composeRule.onNodeWithTag(GoalsTags.item("g1")).assertIsDisplayed()
        composeRule.onNodeWithText("Une erreur est survenue sur le serveur. Réessayez plus tard.")
            .assertIsDisplayed()
    }

    @Test
    fun theButtons_reportTheirGoal() {
        var created = 0
        var edited: GoalSummary? = null
        var asked: GoalSummary? = null
        show(
            GoalsUiState(goals = listOf(wishlist, set), isLoading = false),
            GoalsActions(
                onCreate = { created++ },
                onEdit = { edited = it },
                onAskDelete = { asked = it }
            )
        )

        composeRule.onNodeWithTag(GoalsTags.CREATE).performClick()
        composeRule.onNodeWithTag(GoalsTags.edit("g2")).performClick()
        composeRule.onNodeWithTag(GoalsTags.delete("g1")).performClick()

        assertEquals(1, created)
        assertEquals(set, edited)
        assertEquals(wishlist, asked)
    }

    @Test
    fun theNotices_areShownOnlyWhenGiven() {
        show(GoalsUiState(goals = listOf(wishlist), isLoading = false, notice = GoalsNotice.SAVED))

        composeRule.onNodeWithText("Objectif enregistré.").assertIsDisplayed()
    }

    @Test
    fun aDeletion_isNoticedOnceDone() {
        show(GoalsUiState(goals = listOf(set), isLoading = false, notice = GoalsNotice.DELETED))

        composeRule.onNodeWithText("Objectif supprimé.").assertIsDisplayed()
    }

    @Test
    fun theDeletionDialog_namesTheGoal_andOffersToConfirmOrCancel() {
        var confirmed = 0
        var cancelled = 0
        show(
            GoalsUiState(goals = listOf(wishlist), isLoading = false, pendingDelete = wishlist),
            GoalsActions(onConfirmDelete = { confirmed++ }, onCancelDelete = { cancelled++ })
        )

        composeRule.onNodeWithTag(GoalsTags.DELETE_DIALOG).assertIsDisplayed()
        composeRule.onNodeWithText("Supprimer cet objectif?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "« Ma wishlist » sera supprimé. Votre inventaire et vos autres objectifs ne changent pas."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.DELETE_CONFIRM).performClick()
        composeRule.onNodeWithTag(GoalsTags.DELETE_CANCEL).performClick()

        assertEquals(1, confirmed)
        assertEquals(1, cancelled)
    }

    @Test
    fun whileDeleting_theButtonsAreDisabled() {
        show(
            GoalsUiState(
                goals = listOf(wishlist),
                isLoading = false,
                pendingDelete = wishlist,
                isDeleting = true
            )
        )

        composeRule.onNodeWithTag(GoalsTags.DELETE_CONFIRM).assertIsNotEnabled()
        composeRule.onNodeWithTag(GoalsTags.DELETE_CANCEL).assertIsNotEnabled()
        composeRule.onNodeWithText("Suppression…").assertIsDisplayed()
    }

    @Test
    fun aFailedDeletion_isShownInTheDialog_withoutSuccess() {
        show(
            GoalsUiState(
                goals = listOf(wishlist),
                isLoading = false,
                pendingDelete = wishlist,
                deleteFailure = RequestFailure.NETWORK
            )
        )

        composeRule.onNodeWithTag(GoalsTags.DELETE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.NOTICE).assertDoesNotExist()
    }

    @Test
    fun theScreen_rendersInTheDarkTheme() {
        show(GoalsUiState(goals = listOf(wishlist, set), isLoading = false), dark = true)

        composeRule.onNodeWithTag(GoalsTags.item("g1")).assertIsDisplayed()
    }
}
