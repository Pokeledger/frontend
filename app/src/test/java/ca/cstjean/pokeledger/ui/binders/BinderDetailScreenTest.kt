package ca.cstjean.pokeledger.ui.binders

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.binders.BinderEntry
import ca.cstjean.pokeledger.domain.binders.BinderRules
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.binders.LineageCoverage
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "fr-w411dp-h2000dp")
class BinderDetailScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val entries = binder().entries

    private fun loaded(sort: BinderSort = BinderSort.CUSTOM, coverage: LineageCoverage? = null) =
        BinderDetailUiState(
            binderId = "b1",
            name = "Famille Évoli",
            sort = sort,
            entries = entries,
            coverage = coverage,
            isLoading = false
        )

    private fun show(
        state: BinderDetailUiState,
        actions: BinderDetailActions = BinderDetailActions(),
        dark: Boolean = false
    ) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) { BinderDetailScreen(state, actions) }
        }
    }

    private fun ids(list: List<BinderEntry>) = list.map { it.id }

    @Test
    fun loading_isAnnounced_andTheNameFallsBackToATitle() {
        show(BinderDetailUiState(binderId = "b1"))

        composeRule.onNodeWithTag(BinderDetailTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithText("Classeur").assertIsDisplayed()
    }

    @Test
    fun aBinderThatNoLongerExists_isExplained() {
        show(BinderDetailUiState(isLoading = false, notFound = true), BinderDetailActions())

        composeRule.onNodeWithTag(BinderDetailTags.NOT_FOUND).assertIsDisplayed()
    }

    @Test
    fun anError_canBeRetried_andIsNotTheEmptyState() {
        var retries = 0
        show(
            BinderDetailUiState(isLoading = false, failure = RequestFailure.NETWORK),
            BinderDetailActions(onRetry = { retries++ })
        )

        composeRule.onNodeWithTag(BinderDetailTags.ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(BinderDetailTags.RETRY).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun anEmptyBinder_saysHowToFillIt() {
        show(BinderDetailUiState(name = "Vide", isLoading = false))

        composeRule.onNodeWithTag(BinderDetailTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Classeur vide").assertIsDisplayed()
        composeRule.onNodeWithTag(BinderDetailTags.EDIT).assertDoesNotExist()
    }

    @Test
    fun theCards_showTheirNameFinishAndQuantity_andOpenOnTap() {
        var opened: String? = null
        show(loaded(), BinderDetailActions(onOpenCard = { opened = it.id }), dark = true)

        composeRule.onNodeWithText("Famille Évoli").assertIsDisplayed()
        composeRule.onNodeWithText("Eevee").assertIsDisplayed()
        composeRule.onNodeWithText("Holo ×1").assertIsDisplayed()
        composeRule.onNodeWithText("Vaporeon").assertIsDisplayed()
        composeRule.onNodeWithTag(BinderDetailTags.entry("e2")).performClick()

        assertEquals("vaporeon", opened)
    }

    @Test
    fun theSortChips_showTheOneInUse_andAskForAnother() {
        val asked = mutableListOf<BinderSort>()
        show(loaded(), BinderDetailActions(onSort = { asked += it }))

        composeRule.onNodeWithTag(BinderDetailTags.sort(BinderSort.CUSTOM)).assertIsSelected()
        composeRule.onNodeWithTag(BinderDetailTags.sort(BinderSort.NUMBER)).performClick()
        composeRule.onNodeWithTag(BinderDetailTags.sort(BinderSort.LINEAGE)).performClick()

        assertEquals(listOf(BinderSort.NUMBER, BinderSort.LINEAGE), asked)
    }

    @Test
    fun theLineageSort_saysHowFarTheDataGoes() {
        show(loaded(BinderSort.LINEAGE, LineageCoverage(2, 3)))

        composeRule.onNodeWithTag(BinderDetailTags.COVERAGE).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Lignée d'évolution connue pour 2 carte(s) sur 3. Les autres sont classées par " +
                "numéro : aucune évolution n'est supposée sans donnée."
        ).assertIsDisplayed()
        // A temporary sort cannot be edited.
        composeRule.onNodeWithTag(BinderDetailTags.EDIT).assertDoesNotExist()
    }

    @Test
    fun theNumberSort_hasNoCoverageNote() {
        show(loaded(BinderSort.NUMBER))

        composeRule.onNodeWithTag(BinderDetailTags.COVERAGE).assertDoesNotExist()
    }

    @Test
    fun theEditButton_startsThePlacement() {
        var started = 0
        show(loaded(), BinderDetailActions(onStartEditing = { started++ }))

        composeRule.onNodeWithTag(BinderDetailTags.EDIT).performClick()

        assertEquals(1, started)
    }

    @Test
    fun aBinderOfOneCard_hasNoEditButton() {
        show(loaded().copy(entries = entries.take(1)))

        composeRule.onNodeWithTag(BinderDetailTags.EDIT).assertDoesNotExist()
    }

    @Test
    fun whileEditing_theSortsAreLocked_theHintIsShown_andSaveAndCancelWork() {
        var saved = 0
        var cancelled = 0
        show(
            loaded().copy(isEditing = true, draft = entries),
            BinderDetailActions(onSave = { saved++ }, onCancelEditing = { cancelled++ })
        )

        composeRule.onNodeWithTag(BinderDetailTags.EDIT_HINT).assertIsDisplayed()
        composeRule.onNodeWithTag(BinderDetailTags.sort(BinderSort.NUMBER)).assertIsNotEnabled()
        composeRule.onNodeWithTag(BinderDetailTags.EDIT).assertDoesNotExist()
        composeRule.onNodeWithTag(BinderDetailTags.SAVE).performClick()
        composeRule.onNodeWithTag(BinderDetailTags.CANCEL).performClick()

        assertEquals(1, saved)
        assertEquals(1, cancelled)
    }

    @Test
    fun whileSaving_thePlacementCannotBeSavedAgainNorCancelled() {
        show(loaded().copy(isEditing = true, draft = entries, isSaving = true))

        composeRule.onNodeWithTag(BinderDetailTags.SAVE).assertIsNotEnabled()
        composeRule.onNodeWithTag(BinderDetailTags.CANCEL).assertIsNotEnabled()
        composeRule.onNodeWithText("Enregistrement…").assertIsDisplayed()
    }

    @Test
    fun whileEditing_everyCardIsShown_withoutHandleOrRemoveButton() {
        show(loaded().copy(isEditing = true, draft = entries))

        entries.forEach {
            composeRule.onNodeWithTag(BinderDetailTags.entry(it.id)).assertIsDisplayed()
            composeRule.onNodeWithTag(BinderDetailTags.remove(it.id)).assertDoesNotExist()
        }
    }

    @Test
    fun theNoticeAndTheOrderError_areShown() {
        show(
            loaded().copy(
                notice = BinderNotice.ORDER_SAVED,
                orderError = OrderError.Request(RequestFailure.NETWORK)
            )
        )

        composeRule.onNodeWithText("Placement enregistré.").assertIsDisplayed()
        composeRule.onNodeWithTag(BinderDetailTags.ORDER_ERROR).assertIsDisplayed()
    }

    @Test
    fun theOutOfDateMessage_andTheRemovedNotice_haveTheirOwnText() {
        show(loaded().copy(notice = BinderNotice.REMOVED, orderError = OrderError.OutOfDate))

        composeRule.onNodeWithText("Carte retirée du classeur. Elle reste dans l'inventaire.")
            .assertIsDisplayed()
        composeRule.onNodeWithText(
            "Le classeur a changé entre-temps : il a été relu. Placez vos cartes de nouveau."
        ).assertIsDisplayed()
    }

    @Test
    fun aFailureWhileCardsAreShown_isShownAboveTheList() {
        show(loaded().copy(failure = RequestFailure.SERVER))

        composeRule.onNodeWithText("Une erreur est survenue sur le serveur. Réessayez plus tard.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Eevee").assertIsDisplayed()
    }

    @Test
    fun theRemoveButton_asksForTheConfirmationOfThatCard() {
        val asked = mutableListOf<String>()
        show(loaded(), BinderDetailActions(onAskRemove = { asked += it.id }))

        composeRule.onNodeWithTag(BinderDetailTags.remove("e1")).performClick()

        assertEquals(listOf("e1"), asked)
    }

    @Test
    fun theRemoveDialog_namesTheCardAndTheBinder_andOffersConfirmAndCancel() {
        var confirmed = 0
        var cancelled = 0
        show(
            loaded().copy(
                pendingRemove = entries.first(),
                removeFailure = RequestFailure.SERVER
            ),
            BinderDetailActions(
                onConfirmRemove = { confirmed++ },
                onCancelRemove = { cancelled++ }
            )
        )

        composeRule.onNodeWithTag(BinderDetailTags.REMOVE_DIALOG).assertIsDisplayed()
        composeRule.onNodeWithText("Retirer du classeur?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "« Eevee » sera retirée du classeur « Famille Évoli ». Elle reste dans votre inventaire."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(BinderDetailTags.REMOVE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(BinderDetailTags.REMOVE_CONFIRM).performClick()
        composeRule.onNodeWithTag(BinderDetailTags.REMOVE_CANCEL).performClick()

        assertEquals(1, confirmed)
        assertEquals(1, cancelled)
    }

    @Test
    fun aRemovalInProgress_cannotBeConfirmedAgainNorCancelled() {
        show(loaded().copy(pendingRemove = entries.first(), isRemoving = true))

        composeRule.onNodeWithTag(BinderDetailTags.REMOVE_CONFIRM).assertIsNotEnabled()
        composeRule.onNodeWithTag(BinderDetailTags.REMOVE_CANCEL).assertIsNotEnabled()
    }

    @Test
    fun cancellingAPlacementWithMoves_asksBeforeDiscardingThem() {
        var discarded = 0
        var kept = 0
        show(
            loaded().copy(isEditing = true, draft = entries.reversed(), askDiscard = true),
            BinderDetailActions(onDiscard = { discarded++ }, onKeepEditing = { kept++ })
        )

        composeRule.onNodeWithTag(BinderDetailTags.DISCARD_DIALOG).assertIsDisplayed()
        composeRule.onNodeWithText("Abandonner le placement?").assertIsDisplayed()
        composeRule.onNodeWithTag(BinderDetailTags.DISCARD_CONFIRM).performClick()
        composeRule.onNodeWithTag(BinderDetailTags.DISCARD_KEEP).performClick()

        assertEquals(1, discarded)
        assertEquals(1, kept)
    }

    // The cards also move without a gesture: a screen reader offers « Monter » and « Descendre ».
    @Test
    fun theAccessibilityActions_moveACardUpAndDown_whileEditing() {
        var state by mutableStateOf(loaded().copy(isEditing = true, draft = entries))
        composeRule.setContent {
            PokeLedgerTheme {
                BinderDetailScreen(
                    state,
                    BinderDetailActions(
                        onMove = { from, to ->
                            state = state.copy(draft = BinderRules.move(state.draft, from, to))
                        }
                    )
                )
            }
        }

        fun customAction(tag: String, label: String): Boolean {
            val node = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
            val action = node.config[SemanticsActions.CustomActions].first { it.label == label }
            var result = false
            composeRule.runOnUiThread { result = action.action() }
            composeRule.waitForIdle()
            return result
        }

        assertTrue(customAction(BinderDetailTags.entry("e1"), "Descendre la carte"))
        assertEquals(listOf("e2", "e1", "e3"), ids(state.draft))
        assertTrue(customAction(BinderDetailTags.entry("e3"), "Monter la carte"))
        assertEquals(listOf("e2", "e3", "e1"), ids(state.draft))
        // Past the ends nothing moves, and the action says so.
        assertEquals(false, customAction(BinderDetailTags.entry("e2"), "Monter la carte"))
        assertEquals(false, customAction(BinderDetailTags.entry("e1"), "Descendre la carte"))
        assertEquals(listOf("e2", "e3", "e1"), ids(state.draft))
    }

    @Test
    fun outsideThePlacement_theRowsOfferNoMoveAction() {
        show(loaded())

        val config = composeRule.onNodeWithTag(
            BinderDetailTags.entry("e1")
        ).fetchSemanticsNode().config

        assertTrue(!config.contains(SemanticsActions.CustomActions))
    }

    @Test
    fun savingDuringADrag_letsTheCardGoBackToItsPocket() {
        var state by mutableStateOf(loaded().copy(isEditing = true, draft = entries))
        var moves = 0
        composeRule.setContent {
            PokeLedgerTheme {
                BinderDetailScreen(state, BinderDetailActions(onMove = { _, _ -> moves++ }))
            }
        }
        val card = composeRule.onNodeWithTag(BinderDetailTags.entry("e1"))
        val before = card.fetchSemanticsNode().boundsInRoot
        val width = before.width

        card.performTouchInput {
            down(center)
            moveBy(Offset(width * 0.3f, 0f))
        }
        composeRule.waitForIdle()
        assertTrue(card.fetchSemanticsNode().boundsInRoot.left > before.left)

        // « Enregistrer le placement » touched with another finger while the first one still drags.
        state = state.copy(isSaving = true)
        composeRule.waitForIdle()
        // Only the horizontal place is compared: the save label may move the grid down.
        assertEquals(before.left, card.fetchSemanticsNode().boundsInRoot.left)
        card.performTouchInput {
            moveBy(Offset(width, 0f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(before.left, card.fetchSemanticsNode().boundsInRoot.left)
        assertEquals(0, moves)
    }

    @Test
    fun draggingACardFromAnywhere_placesItWhereTheFingerGoes() {
        var state by mutableStateOf(loaded().copy(isEditing = true, draft = entries))
        composeRule.setContent {
            PokeLedgerTheme {
                BinderDetailScreen(
                    state,
                    BinderDetailActions(
                        onMove = { from, to ->
                            state = state.copy(draft = BinderRules.move(state.draft, from, to))
                        }
                    )
                )
            }
        }
        val rowWidth = composeRule.onNodeWithTag(BinderDetailTags.entry("e2"))
            .fetchSemanticsNode().size.width.toFloat()

        composeRule.onNodeWithTag(BinderDetailTags.entry("e1")).performTouchInput {
            down(center)
            moveBy(Offset(rowWidth * 0.6f, 0f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(BinderDetailTags.entry("e1")).performTouchInput {
            moveBy(Offset(rowWidth * 0.6f, 0f))
            up()
        }
        composeRule.waitForIdle()

        // The first card was dragged past the second one: it is now second. Nothing was saved yet.
        assertEquals(listOf("e2", "e1", "e3"), ids(state.draft))
        assertEquals(listOf("e1", "e2", "e3"), ids(state.entries))
        composeRule.onNodeWithTag(BinderDetailTags.SAVE).assertIsEnabled()
    }
}
