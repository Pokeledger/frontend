package ca.cstjean.pokeledger

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.ui.AppTags
import ca.cstjean.pokeledger.ui.MainTab
import ca.cstjean.pokeledger.ui.binders.BinderDetailTags
import ca.cstjean.pokeledger.ui.binders.BindersTags
import ca.cstjean.pokeledger.ui.card.CardBinderTags
import ca.cstjean.pokeledger.ui.card.CardDetailTags
import ca.cstjean.pokeledger.ui.catalogue.CatalogueTags
import ca.cstjean.pokeledger.ui.common.BACK_TAG
import ca.cstjean.pokeledger.ui.common.finishChipTag
import ca.cstjean.pokeledger.ui.inventory.InventoryTags
import ca.cstjean.pokeledger.ui.login.LoginTags
import ca.cstjean.pokeledger.ui.more.MoreTags
import ca.cstjean.pokeledger.ui.trades.TradeTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The binders journey through the real activity, wired by Hilt as in production with the simulated
 * services: create, rename and delete a binder, sort and place its cards, place a card in several binders,
 * remove a possession. Each success is announced only once the (simulated) server answered.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w411dp-h4000dp")
class BindersFlowTest {
    @get:Rule
    val activityRule = createAndroidComposeRule<MainActivity>()

    private fun waitForTag(tag: String) = activityRule.waitUntil(WAIT_MILLIS) {
        activityRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForText(text: String) = activityRule.waitUntil(WAIT_MILLIS) {
        activityRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForNoTag(tag: String) = activityRule.waitUntil(WAIT_MILLIS) {
        activityRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
    }

    private fun signIn(identifier: String, password: String) {
        waitForTag(LoginTags.IDENTIFIER)
        activityRule.onNodeWithTag(LoginTags.IDENTIFIER).performTextInput(identifier)
        activityRule.onNodeWithTag(LoginTags.PASSWORD).performTextInput(password)
        activityRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()
        waitForTag(AppTags.BOTTOM_BAR)
    }

    private fun openBinders(identifier: String, password: String) {
        signIn(identifier, password)
        waitForTag(InventoryTags.TAB_BINDERS)
        activityRule.onNodeWithTag(InventoryTags.TAB_BINDERS).performClick()
    }

    // The administrator of the seed has no binder yet; Ash has two, with cards.
    private fun openAsAdmin() =
        openBinders(MockAuthScenarios.ADMIN_EMAIL, MockAuthScenarios.ADMIN_PASSWORD)

    private fun openAsAsh() =
        openBinders(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)

    private fun createBinder(name: String) {
        activityRule.onNodeWithTag(BindersTags.NEW).performClick()
        waitForTag(BindersTags.FORM_NAME)
        activityRule.onNodeWithTag(BindersTags.FORM_NAME).performTextInput(name)
        activityRule.onNodeWithTag(BindersTags.FORM_SAVE).performClick()
    }

    // Where a card is in reading order: line by line, then left to right (the pages hold three per line).
    private fun y(tag: String) =
        activityRule.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.let {
            it.y * LINE + it.x
        }

    // The row, or null while the list is being replaced by the server's answer.
    private fun yOrNull(tag: String): Float? =
        activityRule.onAllNodesWithTag(tag).fetchSemanticsNodes()
            .firstOrNull()?.positionInRoot?.let { it.y * LINE + it.x }

    private fun waitUntilAbove(first: String, second: String) =
        activityRule.waitUntil(WAIT_MILLIS) {
            val a = yOrNull(BinderDetailTags.entry(first))
            val b = yOrNull(BinderDetailTags.entry(second))
            a != null && b != null && a < b
        }

    private fun assertOrder(entryIds: List<String>) {
        val positions = entryIds.map { y(BinderDetailTags.entry(it)) }
        assertEquals("rows are not in the order $entryIds", positions.sorted(), positions)
        assertEquals(entryIds.size, positions.distinct().size)
    }

    // « Par extension »: a row shows three cards; Flareon (n° 136 of the 151 extension) is slid into view.
    private fun showShelfCard(cardId: String) {
        waitForTag(InventoryTags.shelf(SET_151))
        activityRule.onNodeWithTag(InventoryTags.shelf(SET_151))
            .performScrollToNode(hasTestTag(InventoryTags.card(cardId)))
        waitForTag(InventoryTags.card(cardId))
    }

    private fun openFamily() {
        waitForTag(BindersTags.item(FAMILY))
        activityRule.onNodeWithTag(BindersTags.item(FAMILY)).performClick()
        waitForTag(BinderDetailTags.entry("seed-entry-7"))
    }

    @Test
    fun visitingAnOfferOwnerKeepsTheProposalDraft() {
        openAsAsh()
        activityRule.onNodeWithTag(MainTab.TRADES.tag).performClick()
        waitForTag("${TradeTags.OFFER}_seed-offer-1")
        activityRule.onNodeWithTag(
            "${TradeTags.OFFER}_seed-offer-1"
        ).performScrollTo().performClick()
        waitForTag(TradeTags.QUANTITY)
        activityRule.onNodeWithTag(TradeTags.QUANTITY).performTextClearance()
        activityRule.onNodeWithTag(TradeTags.QUANTITY).performTextInput("2")
        activityRule.onNodeWithText("Choisir dans mon inventaire").performScrollTo().performClick()
        waitForTag(InventoryTags.card(EEVEE))
        activityRule.onNodeWithTag(InventoryTags.card(EEVEE)).performScrollTo().performClick()
        waitForTag("proposal_add_card")
        activityRule.waitUntil(WAIT_MILLIS) {
            activityRule.onAllNodesWithTag("proposal_add_card").fetchSemanticsNodes().any {
                !it.config.contains(SemanticsProperties.Disabled)
            }
        }
        activityRule.onNodeWithTag("proposal_add_card").performScrollTo().performClick()
        waitForText("Retirer cette carte")
        activityRule.onNodeWithTag(TradeTags.OPEN_PROFILE).performScrollTo().performClick()
        waitForText("Ondine")
        activityRule.onNodeWithTag(BACK_TAG).performClick()
        waitForTag(TradeTags.QUANTITY)
        activityRule.onNodeWithTag(TradeTags.QUANTITY).assertTextEquals("Quantité", "2")
        activityRule.onNodeWithText("Retirer cette carte").assertExists()
    }

    @Test
    fun leavingStatisticsThroughATabReturnsToTheMoreMenu() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        activityRule.onNodeWithTag(MainTab.MORE.tag).performClick()
        waitForTag(MoreTags.STATISTICS)
        activityRule.onNodeWithTag(MoreTags.STATISTICS).performScrollTo().performClick()
        waitForTag("statistics_content")
        activityRule.onNodeWithTag(MainTab.COLLECTION.tag).performClick()
        waitForTag(InventoryTags.ADD)
        activityRule.onNodeWithTag(MainTab.MORE.tag).performClick()
        waitForTag(MoreTags.STATISTICS)
        activityRule.onNodeWithTag("statistics_content").assertDoesNotExist()
    }

    @Test
    fun leavingADirtyBinderThroughATabAsksBeforeDiscarding() {
        openAsAsh()
        openFamily()
        activityRule.onNodeWithTag(BinderDetailTags.EDIT).performClick()
        val rowWidth = activityRule.onNodeWithTag(BinderDetailTags.entry("seed-entry-5"))
            .fetchSemanticsNode().size.width.toFloat()
        activityRule.onNodeWithTag(BinderDetailTags.entry("seed-entry-7")).performTouchInput {
            down(center)
            moveBy(Offset(rowWidth * 0.6f, 0f))
        }
        activityRule.waitForIdle()
        activityRule.onNodeWithTag(BinderDetailTags.entry("seed-entry-7")).performTouchInput {
            moveBy(Offset(rowWidth * 0.6f, 0f))
            up()
        }
        activityRule.onNodeWithTag(MainTab.COLLECTION.tag).performClick()
        waitForTag(BinderDetailTags.DISCARD_DIALOG)
        activityRule.onNodeWithTag(BinderDetailTags.DISCARD_KEEP).performClick()
        waitForNoTag(BinderDetailTags.DISCARD_DIALOG)
        assertOrder(AFTER_DRAG)
        activityRule.onNodeWithTag(MainTab.CATALOGUE.tag).performClick()
        waitForTag(BinderDetailTags.DISCARD_CONFIRM)
        activityRule.onNodeWithTag(BinderDetailTags.DISCARD_CONFIRM).performClick()
        waitForTag(CatalogueTags.SEARCH)
        activityRule.onNodeWithTag(MainTab.COLLECTION.tag).performClick()
        openFamily()
        assertOrder(PERSONAL)
    }

    @Test
    fun creatingABinder_isConfirmedByTheServer_andVisibleAfterReloading() {
        openAsAdmin()
        waitForTag(BindersTags.EMPTY)

        createBinder("  Mes holos ")
        waitForTag(BindersTags.NOTICE)
        waitForText("0 carte")

        activityRule.onNodeWithText("Classeur créé.").assertIsDisplayed()
        activityRule.onNodeWithText("Mes holos").assertIsDisplayed()
        // A new Activity: the binder comes back from the (simulated) server, not from the screen.
        activityRule.activityRule.scenario.recreate()
        waitForText("Mes holos")
    }

    @Test
    fun anInvalidName_isFlagged_andAServerErrorKeepsWhatWasTyped_withNoSuccessShown() {
        openAsAdmin()
        waitForTag(BindersTags.EMPTY)

        activityRule.onNodeWithTag(BindersTags.NEW).performClick()
        waitForTag(BindersTags.FORM_NAME)
        activityRule.onNodeWithTag(BindersTags.FORM_SAVE).performClick()
        waitForText("Donnez un nom au classeur.")

        // The simulated server fails for a binder named "servererror".
        activityRule.onNodeWithTag(BindersTags.FORM_NAME).performTextInput("servererror")
        activityRule.onNodeWithTag(BindersTags.FORM_SAVE).performClick()
        waitForTag(BindersTags.FORM_ERROR)

        activityRule.onNodeWithText("Une erreur est survenue sur le serveur. Réessayez plus tard.")
            .assertIsDisplayed()
        activityRule.onNodeWithText("servererror").assertIsDisplayed()
        assertEquals(
            0,
            activityRule.onAllNodesWithTag(BindersTags.NOTICE).fetchSemanticsNodes().size
        )
        assertEquals(
            1,
            activityRule.onAllNodesWithTag(BindersTags.EMPTY).fetchSemanticsNodes().size
        )
    }

    @Test
    fun renaming_thenDeleting_askFirst_andTheCardsStayInTheInventory() {
        openAsAsh()
        waitForTag(BindersTags.item(FAMILY))

        activityRule.onNodeWithTag(BindersTags.menu(FAMILY)).performClick()
        activityRule.onNodeWithTag(BindersTags.rename(FAMILY)).performClick()
        waitForTag(BindersTags.FORM_NAME)
        activityRule.onNodeWithTag(BindersTags.FORM_NAME).performTextClearance()
        activityRule.onNodeWithTag(BindersTags.FORM_NAME).performTextInput("Eeveelutions")
        activityRule.onNodeWithTag(BindersTags.FORM_SAVE).performClick()
        waitForText("Classeur renommé.")
        waitForText("Eeveelutions")

        activityRule.onNodeWithTag(BindersTags.menu(FAMILY)).performClick()
        activityRule.onNodeWithTag(BindersTags.delete(FAMILY)).performClick()
        waitForTag(BindersTags.DELETE_DIALOG)
        activityRule.onNodeWithTag(BindersTags.DELETE_CANCEL).performClick()
        waitForNoTag(BindersTags.DELETE_DIALOG)
        activityRule.onNodeWithText("Eeveelutions").assertIsDisplayed()

        activityRule.onNodeWithTag(BindersTags.menu(FAMILY)).performClick()
        activityRule.onNodeWithTag(BindersTags.delete(FAMILY)).performClick()
        waitForTag(BindersTags.DELETE_CONFIRM)
        activityRule.onNodeWithText(
            "« Eeveelutions » sera supprimé. Vos cartes restent dans votre inventaire : " +
                "seule l'organisation du classeur disparaît."
        ).assertIsDisplayed()
        activityRule.onNodeWithTag(BindersTags.DELETE_CONFIRM).performClick()
        waitForText("Classeur supprimé. Vos cartes sont toujours dans l'inventaire.")
        waitForNoTag(BindersTags.item(FAMILY))

        activityRule.onNodeWithTag(InventoryTags.TAB_INVENTORY).performClick()
        showShelfCard(FLAREON)
    }

    @Test
    fun theSorts_areViews_andThePersonalOrderIsRestoredAfterThem() {
        openAsAsh()
        openFamily()

        // The personal order of the seed is not the order of the numbers.
        assertOrder(PERSONAL)

        activityRule.onNodeWithTag(BinderDetailTags.sort(BinderSort.NUMBER)).performClick()
        waitUntilAbove("seed-entry-8", "seed-entry-7")
        assertOrder(BY_NUMBER)

        activityRule.onNodeWithTag(BinderDetailTags.sort(BinderSort.LINEAGE)).performClick()
        waitForTag(BinderDetailTags.COVERAGE)
        activityRule.onNodeWithText(
            "Lignée d'évolution connue pour 6 carte(s) sur 6. Les autres sont classées par " +
                "numéro : aucune évolution n'est supposée sans donnée."
        ).assertIsDisplayed()
        assertOrder(BY_LINEAGE)

        activityRule.onNodeWithTag(BinderDetailTags.sort(BinderSort.CUSTOM)).performClick()
        waitUntilAbove("seed-entry-7", "seed-entry-8")
        assertOrder(PERSONAL)
        assertEquals(
            0,
            activityRule.onAllNodesWithTag(BinderDetailTags.COVERAGE).fetchSemanticsNodes().size
        )
        // The sorts are reloaded from the server: a new Activity gives the saved order back too.
        activityRule.activityRule.scenario.recreate()
        waitForTag(BinderDetailTags.entry("seed-entry-7"))
        assertOrder(PERSONAL)
    }

    @Test
    fun draggingACard_savesThePersonalOrder_whichComesBackAfterReloading() {
        openAsAsh()
        openFamily()
        activityRule.onNodeWithTag(BinderDetailTags.EDIT).performClick()
        waitForTag(BinderDetailTags.entry("seed-entry-7"))
        val rowWidth = activityRule.onNodeWithTag(BinderDetailTags.entry("seed-entry-5"))
            .fetchSemanticsNode().size.width.toFloat()

        activityRule.onNodeWithTag(BinderDetailTags.entry("seed-entry-7")).performTouchInput {
            down(center)
            moveBy(Offset(rowWidth * 0.6f, 0f))
        }
        activityRule.waitForIdle()
        activityRule.onNodeWithTag(BinderDetailTags.entry("seed-entry-7")).performTouchInput {
            moveBy(Offset(rowWidth * 0.6f, 0f))
            up()
        }
        activityRule.waitForIdle()
        assertOrder(AFTER_DRAG)
        // Nothing is saved before « Enregistrer le placement ».
        assertEquals(
            0,
            activityRule.onAllNodesWithTag(BinderDetailTags.NOTICE).fetchSemanticsNodes().size
        )

        activityRule.onNodeWithTag(BinderDetailTags.SAVE).performClick()
        waitForText("Placement enregistré.")
        assertOrder(AFTER_DRAG)

        activityRule.activityRule.scenario.recreate()
        waitForTag(BinderDetailTags.entry("seed-entry-5"))
        assertOrder(AFTER_DRAG)
    }

    @Test
    fun cancellingAPlacementWithMoves_asksFirst_andKeepsTheSavedOrder() {
        openAsAsh()
        openFamily()
        activityRule.onNodeWithTag(BinderDetailTags.EDIT).performClick()
        waitForTag(BinderDetailTags.entry("seed-entry-7"))
        val rowWidth = activityRule.onNodeWithTag(BinderDetailTags.entry("seed-entry-5"))
            .fetchSemanticsNode().size.width.toFloat()
        activityRule.onNodeWithTag(BinderDetailTags.entry("seed-entry-7")).performTouchInput {
            down(center)
            moveBy(Offset(rowWidth * 0.6f, 0f))
        }
        activityRule.waitForIdle()
        activityRule.onNodeWithTag(BinderDetailTags.entry("seed-entry-7")).performTouchInput {
            moveBy(Offset(rowWidth * 0.6f, 0f))
            up()
        }
        activityRule.waitForIdle()

        activityRule.onNodeWithTag(BinderDetailTags.CANCEL).performClick()
        waitForTag(BinderDetailTags.DISCARD_DIALOG)
        activityRule.onNodeWithTag(BinderDetailTags.DISCARD_KEEP).performClick()
        waitForNoTag(BinderDetailTags.DISCARD_DIALOG)
        activityRule.onNodeWithTag(BinderDetailTags.CANCEL).performClick()
        waitForTag(BinderDetailTags.DISCARD_CONFIRM)
        activityRule.onNodeWithTag(BinderDetailTags.DISCARD_CONFIRM).performClick()
        waitForTag(BinderDetailTags.EDIT)

        assertOrder(PERSONAL)
    }

    @Test
    fun removingACardFromABinder_asksFirst_andItStaysInTheInventory() {
        openAsAsh()
        openFamily()

        activityRule.onNodeWithTag(BinderDetailTags.remove("seed-entry-7")).performClick()
        waitForTag(BinderDetailTags.REMOVE_DIALOG)
        activityRule.onNodeWithText(
            "« Flareon » sera retirée du classeur « Famille Évoli ». Elle reste dans votre inventaire."
        ).assertIsDisplayed()
        activityRule.onNodeWithTag(BinderDetailTags.REMOVE_CANCEL).performClick()
        waitForNoTag(BinderDetailTags.REMOVE_DIALOG)
        activityRule.onNodeWithTag(BinderDetailTags.entry("seed-entry-7")).assertIsDisplayed()

        activityRule.onNodeWithTag(BinderDetailTags.remove("seed-entry-7")).performClick()
        waitForTag(BinderDetailTags.REMOVE_CONFIRM)
        activityRule.onNodeWithTag(BinderDetailTags.REMOVE_CONFIRM).performClick()
        waitForText("Carte retirée du classeur. Elle reste dans l'inventaire.")
        waitForNoTag(BinderDetailTags.entry("seed-entry-7"))

        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(BindersTags.item(FAMILY))
        waitForText("5 cartes")
        activityRule.onNodeWithTag(InventoryTags.TAB_INVENTORY).performClick()
        showShelfCard(FLAREON)
    }

    @Test
    fun aCardInTwoFinishes_goesInSeveralBinders_keepsItsQuantity_andLeavesThemWhenRemoved() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        waitForTag(InventoryTags.card(EEVEE))
        activityRule.onNodeWithTag(InventoryTags.card(EEVEE)).performClick()
        waitForTag(CardDetailTags.BINDER)
        waitForText("Famille Évoli")
        activityRule.onNodeWithText("2 (Normale ×1, Holo ×1)").performScrollTo().assertIsDisplayed()

        // The holo copy is in « Famille Évoli » already: the card is there, whatever the finish.
        activityRule.onNodeWithTag(CardDetailTags.BINDER).performScrollTo().performClick()
        waitForTag(CardBinderTags.PICKER)
        waitForTag(CardBinderTags.inBinder(FAMILY))
        activityRule.onNodeWithTag(finishChipTag(Finish.NORMAL)).performClick()
        waitForTag(CardBinderTags.inBinder(FAMILY))
        // A search narrows the list as it is typed: only « À échanger » matches.
        activityRule.onNodeWithTag(CardBinderTags.PICKER_SEARCH).performTextInput("éch")
        waitForNoTag(CardBinderTags.inBinder(FAMILY))
        // The normal copy represents the card in « À échanger »; nothing is left to add: the picker closes.
        activityRule.onNodeWithTag(CardBinderTags.place(TRADE)).performClick()
        waitForNoTag(CardBinderTags.PICKER)
        waitForTag(CardBinderTags.PLACED_NOTE)
        waitForText("Famille Évoli, À échanger")
        activityRule.onNodeWithText("2 (Normale ×1, Holo ×1)").performScrollTo().assertIsDisplayed()

        // Removing the normal copy from the inventory says what follows, then takes it out of the binder.
        activityRule.onNodeWithTag(CardDetailTags.remove("seed-possession-4"))
            .performScrollTo().performClick()
        waitForTag(CardDetailTags.REMOVE_CONFIRM)
        // The binders are read again after the placement: the message follows what the server holds.
        waitForText("Elle sera aussi retirée de 1 classeur : « À échanger ».")
        activityRule.onNodeWithText(
            "Vos objectifs et votre wishlist ne changent pas."
        ).assertIsDisplayed()
        activityRule.onNodeWithTag(CardDetailTags.REMOVE_CONFIRM).performClick()
        waitForText("1 (Holo ×1)")
        waitForNoTag(CardDetailTags.REMOVE_CONFIRM)

        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        waitForTag(InventoryTags.TAB_BINDERS)
        activityRule.onNodeWithTag(InventoryTags.TAB_BINDERS).performClick()
        waitForTag(BindersTags.item(TRADE))
        activityRule.onNodeWithText("0 carte").assertIsDisplayed()
        activityRule.onNodeWithText("6 cartes").assertIsDisplayed()
    }

    @Test
    fun theAddButton_isOnlyOnTheInventoryTab_notOnTheBinderTab() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        waitForTag(InventoryTags.ADD)

        activityRule.onNodeWithTag(InventoryTags.TAB_BINDERS).performClick()
        waitForTag(BindersTags.NEW)
        assertEquals(
            0,
            activityRule.onAllNodesWithTag(InventoryTags.ADD).fetchSemanticsNodes().size
        )

        activityRule.onNodeWithTag(InventoryTags.TAB_INVENTORY).performClick()
        waitForTag(InventoryTags.ADD)
    }

    @Test
    fun theInventory_isByExtensionByDefault_andTheCardViewOffersItsSorts() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        waitForTag(InventoryTags.header("sv3pt5"))
        activityRule.onNodeWithText("151").assertIsDisplayed()
        assertEquals(
            0,
            activityRule.onAllNodesWithTag(
                InventoryTags.sort(InventorySort.NAME)
            ).fetchSemanticsNodes().size
        )

        activityRule.onNodeWithTag(InventoryTags.VIEW_CARD).performClick()
        // The filters and the order are shown on demand.
        activityRule.onNodeWithTag(InventoryTags.FILTERS).performClick()
        waitForTag(InventoryTags.QUANTITY_ORDER)
        activityRule.waitUntil(WAIT_MILLIS) {
            activityRule.onAllNodesWithTag(
                InventoryTags.header("sv3pt5")
            ).fetchSemanticsNodes().isEmpty()
        }
        // Rareté is a filter now, not a sort; the cards are ordered by name or by quantity.
        assertEquals(
            0,
            activityRule.onAllNodesWithTag(
                InventoryTags.sort(InventorySort.RARITY)
            ).fetchSemanticsNodes().size
        )
        activityRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).performClick()
        activityRule.onNodeWithTag("${InventoryTags.QUANTITY_ORDER}_QUANTITY_ASC").performClick()
        waitForTag(InventoryTags.card(EEVEE))

        activityRule.onNodeWithTag(InventoryTags.VIEW_SET).performClick()
        waitForTag(InventoryTags.header("sv3pt5"))
    }

    @Test
    fun aCardNotOwned_cannotEnterABinder_andPointsToTheWishlist() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        activityRule.onNodeWithTag(MainTab.CATALOGUE.tag).performClick()
        waitForTag(CatalogueTags.SEARCH)
        activityRule.onNodeWithTag(CatalogueTags.SEARCH).performTextInput("umbreon")
        waitForTag(CatalogueTags.card(UMBREON))
        activityRule.onNodeWithTag(CatalogueTags.card(UMBREON)).performClick()
        waitForTag(CardBinderTags.UNOWNED_NOTE)
        assertEquals(
            0,
            activityRule.onAllNodesWithTag(CardDetailTags.BINDER).fetchSemanticsNodes().size
        )

        activityRule.onNodeWithTag(CardBinderTags.OPEN_GOALS).performScrollTo().performClick()
        waitForText("Sélection personnelle · 6 cartes sur 9")
    }

    private companion object {
        const val WAIT_MILLIS = 15_000L

        // Wider than any screen: a lower line always comes after, whatever the column.
        const val LINE = 100_000f
        const val FAMILY = "seed-binder-eevee"
        const val TRADE = "seed-binder-trade"
        const val EEVEE = "sv3pt5-133"
        const val FLAREON = "sv3pt5-136"
        const val SET_151 = "sv3pt5"
        const val UMBREON = "sv8pt5-60"

        private fun entries(vararg numbers: Int) = numbers.map { "seed-entry-$it" }

        // The seed gives « Famille Évoli » a personal order that is not the order of the numbers.
        val PERSONAL = entries(7, 5, 6, 3, 9, 8)
        val BY_NUMBER = entries(8, 9, 3, 5, 6, 7)
        val BY_LINEAGE = entries(3, 8, 9, 5, 6, 7)
        val AFTER_DRAG = entries(5, 7, 6, 3, 9, 8)
    }
}
