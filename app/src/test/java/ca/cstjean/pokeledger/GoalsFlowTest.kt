package ca.cstjean.pokeledger

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios
import ca.cstjean.pokeledger.ui.AppTags
import ca.cstjean.pokeledger.ui.MainTab
import ca.cstjean.pokeledger.ui.addcard.AddCardTags
import ca.cstjean.pokeledger.ui.card.CardDetailTags
import ca.cstjean.pokeledger.ui.catalogue.CatalogueTags
import ca.cstjean.pokeledger.ui.goals.GoalEditorStep
import ca.cstjean.pokeledger.ui.goals.GoalEditorTags
import ca.cstjean.pokeledger.ui.goals.GoalsTags
import ca.cstjean.pokeledger.ui.inventory.InventoryTags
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

    // The progress line only exists on the list: the name also sits in the form while it closes.
    private fun waitForListedGoal() = waitForText("Wishlist · 0 cartes sur 1")

    private fun signIn(identifier: String, password: String) {
        waitForTag(LoginTags.IDENTIFIER)
        activityRule.onNodeWithTag(LoginTags.IDENTIFIER).performTextInput(identifier)
        activityRule.onNodeWithTag(LoginTags.PASSWORD).performTextInput(password)
        activityRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()
        waitForTag(AppTags.BOTTOM_BAR)
    }

    // The administrator of the seed has no goal yet.
    private fun openGoals() {
        signIn(MockAuthScenarios.ADMIN_EMAIL, MockAuthScenarios.ADMIN_PASSWORD)
        activityRule.onNodeWithTag(MainTab.GOALS.tag).performClick()
        waitForTag(GoalsTags.EMPTY)
    }

    @Test
    fun addingAWantedCard_raisesTheProgressOfTheGoal() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        activityRule.onNodeWithTag(MainTab.GOALS.tag).performClick()
        waitForText("Sélection personnelle · 6 cartes sur 9")
        activityRule.onNodeWithText("67 %").assertIsDisplayed()
        waitForTag(GoalsTags.stripCard(EEVEE_GOAL, UMBREON))

        activityRule.onNodeWithTag(MainTab.CATALOGUE.tag).performClick()
        waitForTag(CatalogueTags.SEARCH)
        activityRule.onNodeWithTag(CatalogueTags.SEARCH).performTextInput("umbreon")
        waitForTag(CatalogueTags.card(UMBREON))
        activityRule.onNodeWithTag(CatalogueTags.card(UMBREON)).performClick()
        waitForTag(CardDetailTags.ADD)
        activityRule.onNodeWithTag(CardDetailTags.ADD).performScrollTo().performClick()
        waitForTag(AddCardTags.CONFIRM)
        activityRule.onNodeWithTag(AddCardTags.CONFIRM).performScrollTo().performClick()
        waitForText("1 (Normale ×1)")

        activityRule.onNodeWithTag(MainTab.GOALS.tag).performClick()
        waitForText("Sélection personnelle · 7 cartes sur 9")
        activityRule.onNodeWithText("78 %").assertIsDisplayed()
        // The cards of the goal are read again after the list: Umbreon leaves the missing ones.
        activityRule.waitUntil(WAIT_MILLIS) {
            activityRule.onAllNodesWithTag(GoalsTags.stripCard(EEVEE_GOAL, UMBREON))
                .fetchSemanticsNodes().isEmpty()
        }
    }

    private fun openMenu(name: String) {
        activityRule.onNodeWithContentDescription("Actions de l'objectif $name").performClick()
    }

    // « ⋮ », « Modifier », then « Suivant »: an existing goal opens on its name, its cards come next.
    private fun editFromTheMenu(name: String) {
        openMenu(name)
        activityRule.onNodeWithText("Modifier").performClick()
        waitForTag(GoalEditorTags.NEXT)
        activityRule.onNodeWithTag(GoalEditorTags.NEXT).performClick()
    }

    private fun createWishlist(name: String) {
        activityRule.onNodeWithTag(GoalsTags.CREATE).performClick()
        // Step 1, the type: a wishlist is chosen at first.
        waitForTag(GoalEditorTags.NEXT)
        activityRule.onNodeWithTag(GoalEditorTags.NEXT).performClick()
        waitForTag(GoalEditorTags.NAME)
        activityRule.onNodeWithTag(GoalEditorTags.NAME).performTextInput(name)
        activityRule.onNodeWithTag(GoalEditorTags.NEXT).performClick()
        // Step 3: « + Ajouter des cartes », the catalogue of the goal, the card, « Ajouter à l'objectif ».
        waitForTag(GoalEditorTags.ADD_CARDS)
        activityRule.onNodeWithTag(GoalEditorTags.ADD_CARDS).performClick()
        waitForTag(CatalogueTags.SEARCH)
        activityRule.onNodeWithTag(CatalogueTags.SEARCH).performTextInput("eevee")
        waitForTag(CatalogueTags.card(EEVEE))
        activityRule.onNodeWithTag(CatalogueTags.card(EEVEE)).performClick()
        waitForTag(GoalEditorTags.SHEET_ADD)
        activityRule.onNodeWithTag(GoalEditorTags.SHEET_ADD).performClick()
        waitForTag(GoalEditorTags.PICKER_ADDED)
        // Back: from the cards found to the extensions, then to the cards of the goal.
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(CatalogueTags.SETS)
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(GoalEditorTags.target(EEVEE))
    }

    @Test
    fun creatingAWishlist_isConfirmedByTheServer_andVisibleAfterReloading() {
        openGoals()
        createWishlist("Ma wishlist")

        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performClick()
        waitForTag(GoalsTags.NOTICE)
        waitForListedGoal()

        activityRule.onNodeWithText("Objectif enregistré.").assertIsDisplayed()
        activityRule.onNodeWithText("Ma wishlist").assertIsDisplayed()

        // A new Activity: the goal comes back from the (simulated) server, not from the screen.
        activityRule.activityRule.scenario.recreate()
        waitForText("Ma wishlist")
        activityRule.onNodeWithText("Wishlist · 0 cartes sur 1").assertIsDisplayed()
    }

    @Test
    fun anInvalidQuantity_isFlagged_andNothingIsSavedNorAnnounced() {
        openGoals()
        createWishlist("Ma wishlist")
        activityRule.onNodeWithTag(GoalEditorTags.fold(EEVEE)).performClick()
        activityRule.onNodeWithTag(
            GoalEditorTags.quantity(EEVEE)
        ).performTextClearance()
        activityRule.onNodeWithTag(GoalEditorTags.quantity(EEVEE)).performTextInput("0")

        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performClick()

        waitForText("La quantité doit être d'au moins 1.")
        assertEquals(0, activityRule.onAllNodesWithTag(GoalsTags.NOTICE).fetchSemanticsNodes().size)
        activityRule.onNodeWithTag(GoalEditorTags.target(EEVEE)).assertIsDisplayed()
    }

    @Test
    fun aServerError_keepsTheTypedValues_andShowsNoSuccess() {
        openGoals()
        // The simulated server fails for a goal named "servererror".
        createWishlist("servererror")

        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performClick()
        waitForTag(GoalEditorTags.SAVE_ERROR)

        activityRule.onNodeWithText("Une erreur est survenue sur le serveur. Réessayez plus tard.")
            .assertIsDisplayed()
        assertEquals(0, activityRule.onAllNodesWithTag(GoalsTags.NOTICE).fetchSemanticsNodes().size)
        activityRule.onNodeWithTag(GoalEditorTags.target(EEVEE)).assertIsDisplayed()
        // The name stays in the form, on the « Nom » step.
        activityRule.onNodeWithTag(GoalEditorTags.step(GoalEditorStep.DETAILS)).performClick()
        activityRule.onNodeWithText("servererror").assertIsDisplayed()
    }

    @Test
    fun editingAGoal_showsItsCardsAsNotOwned_andTheChangeSurvivesAReload() {
        openGoals()
        createWishlist("Ma wishlist")
        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performClick()
        waitForTag(GoalsTags.NOTICE)
        waitForListedGoal()

        editFromTheMenu("Ma wishlist")
        waitForTag(GoalEditorTags.target(EEVEE))
        waitForText("Non possédée")
        activityRule.onNodeWithTag(GoalEditorTags.fold(EEVEE)).performClick()
        activityRule.onNodeWithTag(
            GoalEditorTags.quantity(EEVEE)
        ).performTextClearance()
        activityRule.onNodeWithTag(GoalEditorTags.quantity(EEVEE)).performTextInput("4")
        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performClick()
        waitForTag(GoalsTags.NOTICE)
        waitForListedGoal()

        editFromTheMenu("Ma wishlist")
        waitForText("Non possédée")
        activityRule.onNodeWithText("Quantité 4", substring = true).assertIsDisplayed()
    }

    @Test
    fun deleting_asksFirst_thenTheGoalDisappearsOnceTheServerConfirmed() {
        openGoals()
        createWishlist("Ma wishlist")
        activityRule.onNodeWithTag(GoalEditorTags.SAVE).performClick()
        waitForListedGoal()

        openMenu("Ma wishlist")
        activityRule.onNodeWithText("Supprimer").performClick()
        waitForTag(GoalsTags.DELETE_DIALOG)
        activityRule.onNodeWithTag(GoalsTags.DELETE_CANCEL).performClick()
        activityRule.onNodeWithText("Ma wishlist").assertIsDisplayed()

        openMenu("Ma wishlist")
        activityRule.onNodeWithText("Supprimer").performClick()
        waitForTag(GoalsTags.DELETE_CONFIRM)
        activityRule.onNodeWithTag(GoalsTags.DELETE_CONFIRM).performClick()
        waitForText("Objectif supprimé.")
        waitForTag(GoalsTags.EMPTY)
    }

    @Test
    fun back_leavesTheEditorWithoutSaving_thenTheGoalsForTheCollection() {
        openGoals()
        activityRule.onNodeWithTag(GoalsTags.CREATE).performClick()
        waitForTag(GoalEditorTags.NEXT)

        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(GoalsTags.EMPTY)
        activityRule.activity.onBackPressedDispatcher.onBackPressed()

        waitForTag(InventoryTags.SEARCH)
    }

    private companion object {
        const val WAIT_MILLIS = 15_000L
        const val EEVEE = "sv3pt5-133"
        const val UMBREON = "sv8pt5-60"
        const val EEVEE_GOAL = "seed-goal-eevee"
    }
}
