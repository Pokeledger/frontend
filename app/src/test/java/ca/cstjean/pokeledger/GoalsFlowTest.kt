package ca.cstjean.pokeledger

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios
import ca.cstjean.pokeledger.ui.goals.GoalEditorTags
import ca.cstjean.pokeledger.ui.goals.GoalsTags
import ca.cstjean.pokeledger.ui.home.HomeTags
import ca.cstjean.pokeledger.ui.login.LoginTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The goals journey through the real activity, wired by Hilt as in production with the simulated
 * services: create, see it after a reload, edit, delete. Each success is announced only once the
 * (simulated) server answered.
 */
@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en-w411dp-h4000dp")
class GoalsFlowTest {
    @get:Rule
    val activityRule = createAndroidComposeRule<MainActivity>()

    private fun waitForTag(tag: String) = activityRule.waitUntil(WAIT_MILLIS) {
        activityRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForText(text: String) = activityRule.waitUntil(WAIT_MILLIS) {
        activityRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    // "Wanted cards: 1" only exists on the list: the name also sits in the form while it closes.
    private fun waitForListedGoal() = waitForText("Cartes recherchées : 1")

    private fun openGoals() {
        waitForTag(LoginTags.IDENTIFIER)
        activityRule.onNodeWithTag(
            LoginTags.IDENTIFIER
        ).performTextInput(MockAuthScenarios.USER_EMAIL)
        activityRule.onNodeWithTag(
            LoginTags.PASSWORD
        ).performTextInput(MockAuthScenarios.USER_PASSWORD)
        activityRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()
        waitForTag(HomeTags.GOALS)
        activityRule.onNodeWithTag(HomeTags.GOALS).performScrollTo().performClick()
        waitForTag(GoalsTags.EMPTY)
    }

    private fun createWishlist(name: String) {
        activityRule.onNodeWithTag(GoalsTags.CREATE).performClick()
        waitForTag(GoalEditorTags.NAME)
        activityRule.onNodeWithTag(GoalEditorTags.NAME).performTextInput(name)
        activityRule.onNodeWithTag(GoalEditorTags.QUERY).performTextInput("eevee")
        activityRule.onNodeWithTag(GoalEditorTags.SEARCH).performClick()
        waitForTag(GoalEditorTags.add("mock-card-eevee"))
        activityRule.onNodeWithTag(GoalEditorTags.add("mock-card-eevee")).performClick()
        waitForTag(GoalEditorTags.target("mock-card-eevee"))
    }

    @Test
    fun creatingAWishlist_isConfirmedByTheServer_andVisibleAfterReloading() {
        openGoals()
        createWishlist("Ma wishlist")

        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performScrollTo().performClick()
        waitForTag(GoalsTags.NOTICE)
        waitForListedGoal()

        activityRule.onNodeWithText("Objectif enregistré.").assertIsDisplayed()
        activityRule.onNodeWithText("Ma wishlist").assertIsDisplayed()

        // A new Activity: the goal comes back from the (simulated) server, not from the screen.
        activityRule.activityRule.scenario.recreate()
        waitForText("Ma wishlist")
        activityRule.onNodeWithText("Cartes recherchées : 1").assertIsDisplayed()
    }

    @Test
    fun anInvalidQuantity_isFlagged_andNothingIsSavedNorAnnounced() {
        openGoals()
        createWishlist("Ma wishlist")
        activityRule.onNodeWithTag(
            GoalEditorTags.quantity("mock-card-eevee")
        ).performTextClearance()
        activityRule.onNodeWithTag(GoalEditorTags.quantity("mock-card-eevee")).performTextInput("0")

        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performScrollTo().performClick()

        waitForText("La quantité doit être d'au moins 1.")
        assertEquals(0, activityRule.onAllNodesWithTag(GoalsTags.NOTICE).fetchSemanticsNodes().size)
        activityRule.onNodeWithTag(GoalEditorTags.NAME).assertIsDisplayed()
    }

    @Test
    fun aServerError_keepsTheTypedValues_andShowsNoSuccess() {
        openGoals()
        // The simulated server fails for a goal named "servererror".
        createWishlist("servererror")

        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performScrollTo().performClick()
        waitForTag(GoalEditorTags.SAVE_ERROR)

        activityRule.onNodeWithText("Une erreur est survenue sur le serveur. Réessayez plus tard.")
            .assertIsDisplayed()
        activityRule.onNodeWithText("servererror").assertIsDisplayed()
        assertEquals(0, activityRule.onAllNodesWithTag(GoalsTags.NOTICE).fetchSemanticsNodes().size)
        activityRule.onNodeWithTag(GoalEditorTags.target("mock-card-eevee")).assertIsDisplayed()
    }

    @Test
    fun editingAGoal_showsItsCardsAsNotOwned_andTheChangeSurvivesAReload() {
        openGoals()
        createWishlist("Ma wishlist")
        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performScrollTo().performClick()
        waitForTag(GoalsTags.NOTICE)
        waitForListedGoal()

        activityRule.onNodeWithText("Modifier").performClick()
        waitForTag(GoalEditorTags.target("mock-card-eevee"))
        waitForText("Non possédée")
        activityRule.onNodeWithTag(
            GoalEditorTags.quantity("mock-card-eevee")
        ).performTextClearance()
        activityRule.onNodeWithTag(GoalEditorTags.quantity("mock-card-eevee")).performTextInput("4")
        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performScrollTo().performClick()
        waitForTag(GoalsTags.NOTICE)
        waitForListedGoal()

        activityRule.onNodeWithText("Modifier").performClick()
        waitForText("Non possédée")
        activityRule.onNodeWithText("4").assertIsDisplayed()
    }

    @Test
    fun deleting_asksFirst_thenTheGoalDisappearsOnceTheServerConfirmed() {
        openGoals()
        createWishlist("Ma wishlist")
        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performScrollTo().performClick()
        waitForListedGoal()

        activityRule.onNodeWithText("Supprimer").performClick()
        waitForTag(GoalsTags.DELETE_DIALOG)
        activityRule.onNodeWithTag(GoalsTags.DELETE_CANCEL).performClick()
        activityRule.onNodeWithText("Ma wishlist").assertIsDisplayed()

        activityRule.onNodeWithText("Supprimer").performClick()
        waitForTag(GoalsTags.DELETE_CONFIRM)
        activityRule.onNodeWithTag(GoalsTags.DELETE_CONFIRM).performClick()
        waitForText("Objectif supprimé.")
        waitForTag(GoalsTags.EMPTY)
    }

    @Test
    fun back_leavesTheEditorWithoutSaving_thenTheGoalsForTheHome() {
        openGoals()
        activityRule.onNodeWithTag(GoalsTags.CREATE).performClick()
        waitForTag(GoalEditorTags.NAME)

        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(GoalsTags.EMPTY)
        activityRule.activity.onBackPressedDispatcher.onBackPressed()

        waitForTag(HomeTags.GREETING)
    }

    private companion object {
        const val WAIT_MILLIS = 15_000L
    }
}
