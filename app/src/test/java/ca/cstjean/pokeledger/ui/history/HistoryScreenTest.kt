package ca.cstjean.pokeledger.ui.history

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.history.HistoryEvent
import ca.cstjean.pokeledger.domain.history.HistoryOrder
import ca.cstjean.pokeledger.domain.history.HistoryQuery
import ca.cstjean.pokeledger.domain.history.HistoryType
import ca.cstjean.pokeledger.domain.history.ImportSummary
import ca.cstjean.pokeledger.domain.history.MovementKind
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The history on a French phone, the only language shipped (the English texts are checked by lint). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w411dp-h2000dp")
class HistoryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        state: HistoryUiState,
        actions: HistoryActions = HistoryActions(),
        dark: Boolean = false
    ) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) { HistoryScreen(state = state, actions = actions) }
        }
    }

    private fun loaded(vararg events: HistoryEvent) =
        HistoryUiState(events = events.toList(), isLoading = false)

    @Test
    fun loading_isAnnounced() {
        show(HistoryUiState(isLoading = true))

        composeRule.onNodeWithTag(HistoryTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithText("Chargement de l'historique…").assertIsDisplayed()
    }

    @Test
    fun empty_saysThereIsNothingYet_andOffersNoRestoration() {
        show(HistoryUiState(isLoading = false))

        composeRule.onNodeWithTag(HistoryTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Aucun événement").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Vos acquisitions, retraits, corrections et imports apparaîtront ici dès le " +
                "premier changement de votre collection."
        ).assertIsDisplayed()
    }

    @Test
    fun everythingIsShownByDefault_andTheChipsSayWhichOnesAreChosen() {
        show(loaded(movement(1)))

        composeRule.onNodeWithTag(HistoryTags.filter(null)).assertIsSelected()
        HistoryType.entries.forEach {
            composeRule.onNodeWithTag(HistoryTags.filter(it)).assertIsNotSelected()
        }
        composeRule.onNodeWithTag(HistoryTags.order(HistoryOrder.NEWEST_FIRST)).assertIsSelected()
        composeRule.onNodeWithTag(HistoryTags.order(HistoryOrder.OLDEST_FIRST))
            .assertIsNotSelected()
        composeRule.onNodeWithText("Tous").assertIsDisplayed()
        composeRule.onNodeWithText("Plus ancien d'abord").assertIsDisplayed()
    }

    @Test
    fun theChips_reportTheTypeAndTheOrderChosen() {
        val types = mutableListOf<HistoryType?>()
        val orders = mutableListOf<HistoryOrder>()
        show(
            loaded(movement(1)),
            HistoryActions(onFilter = { types += it }, onOrder = { orders += it })
        )

        composeRule.onNodeWithTag(HistoryTags.filter(HistoryType.ACQUISITION)).performClick()
        composeRule.onNodeWithTag(HistoryTags.filter(HistoryType.REMOVAL)).performClick()
        composeRule.onNodeWithTag(HistoryTags.filter(null)).performClick()
        composeRule.onNodeWithTag(HistoryTags.order(HistoryOrder.OLDEST_FIRST)).performClick()

        assertEquals(listOf(HistoryType.ACQUISITION, HistoryType.REMOVAL, null), types)
        assertEquals(listOf(HistoryOrder.OLDEST_FIRST), orders)
    }

    @Test
    fun theChosenChips_followTheQuery_andTheFiltersStayOnEveryState() {
        val query = HistoryQuery(HistoryType.REMOVAL, HistoryOrder.OLDEST_FIRST)
        show(HistoryUiState(isLoading = false, query = query))

        composeRule.onNodeWithTag(HistoryTags.filter(HistoryType.REMOVAL)).assertIsSelected()
        composeRule.onNodeWithTag(HistoryTags.filter(null)).assertIsNotSelected()
        composeRule.onNodeWithTag(HistoryTags.order(HistoryOrder.OLDEST_FIRST)).assertIsSelected()
        composeRule.onNodeWithTag(HistoryTags.FILTERS).assertIsDisplayed()
    }

    @Test
    fun aFilterWithNoEvent_saysSoWithoutBlamingTheCollection() {
        show(HistoryUiState(isLoading = false, query = HistoryQuery(HistoryType.IMPORT)))

        composeRule.onNodeWithTag(HistoryTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Aucun événement de ce type pour le moment.")
            .assertIsDisplayed()
    }

    @Test
    fun error_withNothingToShow_offersRetry() {
        var retried = 0
        show(
            HistoryUiState(isLoading = false, failure = RequestFailure.NETWORK),
            HistoryActions(onRetry = { retried++ })
        )

        composeRule.onNodeWithTag(HistoryTags.ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(HistoryTags.RETRY).performClick()

        assertEquals(1, retried)
    }

    @Test
    fun aScannedAcquisition_saysSo_andAnOtherOneDoesNot() {
        show(loaded(movement(1, scanned = true), movement(2)))

        composeRule.onNodeWithTag(HistoryTags.scanned(1)).assertIsDisplayed()
        composeRule.onNodeWithText("Scannée").assertIsDisplayed()
        composeRule.onNodeWithTag(HistoryTags.scanned(2)).assertDoesNotExist()
    }

    @Test
    fun anAcquisition_showsItsDate_type_card_finishAndVariation() {
        val event = movement(1, delta = 2)
        show(loaded(event))

        composeRule.onNodeWithTag(HistoryTags.type(1)).assertTextEquals("Acquisition")
        composeRule.onNodeWithTag(HistoryTags.date(1))
            .assertTextEquals(formatEventDate(event.occurredAt, Locale.FRENCH))
        composeRule.onNodeWithTag(HistoryTags.delta(1)).assertTextEquals("+2 exemplaires")
        composeRule.onNodeWithText("Eevee").assertIsDisplayed()
        composeRule.onNodeWithText("151 · n° 133").assertIsDisplayed()
        composeRule.onNodeWithText("Holo").assertIsDisplayed()
    }

    @Test
    fun aRemoval_isWrittenOut_withTheMinusSign_andSingularForOne() {
        show(
            loaded(
                movement(1, MovementKind.REMOVAL, delta = -1),
                movement(2, MovementKind.REMOVAL, delta = -3)
            )
        )

        composeRule.onNodeWithTag(HistoryTags.type(1)).assertTextEquals("Retrait")
        composeRule.onNodeWithTag(HistoryTags.delta(1)).assertTextEquals("−1 exemplaire")
        composeRule.onNodeWithTag(HistoryTags.delta(2)).assertTextEquals("−3 exemplaires")
    }

    @Test
    fun aCorrection_ofTheFinish_showsTheFinishLeftAndTheOneObtained() {
        show(
            loaded(
                movement(
                    1,
                    MovementKind.CORRECTION,
                    finish = Finish.HOLO,
                    previousFinish = Finish.NORMAL,
                    delta = 2
                )
            )
        )

        composeRule.onNodeWithTag(HistoryTags.type(1)).assertTextEquals("Correction")
        composeRule.onNodeWithText("Normale").assertIsDisplayed()
        composeRule.onNodeWithText("→").assertIsDisplayed()
        composeRule.onNodeWithText("Holo").assertIsDisplayed()
    }

    @Test
    fun aCardWithoutExtensionOrNumber_stillShows() {
        show(
            loaded(
                movement(1, setName = null, number = "25"),
                movement(2, setName = "151", number = null)
            )
        )

        composeRule.onNodeWithText("n° 25").assertIsDisplayed()
        composeRule.onNodeWithText("151").assertIsDisplayed()
    }

    @Test
    fun anImport_isOneLineWithItsBalance_notOneLinePerCard() {
        show(loaded(importEvent(7), movement(6)))

        composeRule.onNodeWithTag(HistoryTags.type(7)).assertTextEquals("Import")
        composeRule.onNodeWithTag(HistoryTags.summary(7)).assertIsDisplayed()
        composeRule.onNodeWithText(
            "214 exemplaires ajoutés · 160 nouvelles cartes · 40 cartes augmentées"
        )
            .assertIsDisplayed()
        composeRule.onNodeWithText("3 lignes non reconnues, ignorées").assertIsDisplayed()
        // The import has no card and no variation of its own.
        composeRule.onNodeWithTag(HistoryTags.delta(7)).assertDoesNotExist()
    }

    @Test
    fun anImportWithoutUnrecognizedLines_hidesThatLine_andOneIsSingular() {
        show(loaded(importEvent(1, ImportSummary(1, 1, 1, 0))))

        composeRule.onNodeWithText("1 exemplaire ajouté · 1 nouvelle carte · 1 carte augmentée")
            .assertIsDisplayed()
        composeRule.onNodeWithText("lignes non reconnues", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("ligne non reconnue", substring = true).assertDoesNotExist()
    }

    @Test
    fun theEndOfTheList_asksForTheNextPage_whenThereIsOne() {
        var asked = 0
        show(
            loaded(movement(3), movement(2), movement(1)).copy(nextCursor = "c"),
            HistoryActions(onLoadMore = { asked++ })
        )

        composeRule.waitForIdle()

        assertTrue(asked >= 1)
    }

    @Test
    fun onTheLastPage_nothingMoreIsAsked() {
        var asked = 0
        show(
            loaded(movement(3), movement(2), movement(1)),
            HistoryActions(onLoadMore = { asked++ })
        )

        composeRule.waitForIdle()

        assertEquals(0, asked)
    }

    @Test
    fun aPageBeingRead_isAnnounced_andAFailedOne_offersRetry_withoutAskingAgain() {
        var asked = 0
        show(
            loaded(
                movement(2),
                movement(1)
            ).copy(nextCursor = "c", moreFailure = RequestFailure.SERVER),
            HistoryActions(onLoadMore = { asked++ })
        )
        composeRule.waitForIdle()

        // A failed page is not read again by itself: the user decides.
        assertEquals(0, asked)
        composeRule.onNodeWithTag(HistoryTags.MORE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(HistoryTags.MORE_RETRY).performClick()
        assertEquals(1, asked)
    }

    @Test
    fun whileThePageLoads_theFooterSaysSo() {
        show(loaded(movement(2), movement(1)).copy(nextCursor = "c", isLoadingMore = true))

        composeRule.onNodeWithTag(HistoryTags.LOADING_MORE).assertIsDisplayed()
        composeRule.onNodeWithText("Chargement de la suite…").assertIsDisplayed()
    }

    @Test
    fun aFailedPull_keepsTheEvents_andShowsTheMessageAbove() {
        show(loaded(movement(1)).copy(failure = RequestFailure.NETWORK))

        composeRule.onNodeWithTag(HistoryTags.REFRESH_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(HistoryTags.event(1)).assertIsDisplayed()
    }

    @Test
    fun noRestoreAction_isOffered_onAnyEvent() {
        show(loaded(movement(2), importEvent(1)))

        composeRule.onNodeWithText(
            "Restaurer",
            substring = true,
            ignoreCase = true
        ).assertDoesNotExist()
        composeRule.onNodeWithText(
            "Annuler",
            substring = true,
            ignoreCase = true
        ).assertDoesNotExist()
    }

    @Test
    fun back_callsTheCaller() {
        var back = 0
        show(loaded(movement(1)), HistoryActions(onBack = { back++ }))

        composeRule.onNodeWithTag(HistoryTags.BACK).performClick()

        assertEquals(1, back)
    }

    @Test
    fun darkTheme_rendersTheList() {
        show(loaded(movement(2), importEvent(1)), dark = true)

        composeRule.onNodeWithTag(HistoryTags.event(2)).assertIsDisplayed()
        composeRule.onNodeWithTag(HistoryTags.event(1)).assertIsDisplayed()
    }
}
