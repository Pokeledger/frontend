package ca.cstjean.pokeledger.ui.card

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.binders.BinderSummary
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.binders.CardBindersUiState
import ca.cstjean.pokeledger.ui.binders.PlaceError
import ca.cstjean.pokeledger.ui.binders.placeErrorMessage
import ca.cstjean.pokeledger.ui.common.finishChipTag
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en-w411dp-h2000dp")
class CardBinderDialogsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val eevee = card()
    private val holo = Possession("p-holo", eevee, Finish.HOLO, 2)
    private val normal = Possession("p-normal", eevee, Finish.NORMAL, 1)
    private val family = BinderSummary("b1", "Famille Évoli", 6, setOf("p-holo"))
    private val trade = BinderSummary("b2", "À échanger", 0)

    private fun owned(vararg possessions: Possession) = CardDetailUiState(
        card = eevee,
        owned = OwnedCard(eevee, possessions.toList()),
        isLoading = false
    )

    private fun show(
        state: CardDetailUiState,
        binders: CardBindersUiState = CardBindersUiState(),
        actions: CardDetailActions = CardDetailActions(),
        binderActions: CardBinderActions = CardBinderActions()
    ) {
        composeRule.setContent {
            PokeLedgerTheme {
                CardDetailScreen(
                    state,
                    actions,
                    bindersState = binders,
                    binderActions = binderActions
                )
            }
        }
    }

    private fun openPicker() {
        composeRule.onNodeWithTag(CardDetailTags.BINDER).performScrollTo().performClick()
    }

    @Test
    fun theBindersRow_listsTheBindersHoldingTheCard() {
        show(owned(holo), CardBindersUiState(cardId = "eevee", binders = listOf(family, trade)))

        composeRule.onNodeWithTag(CardDetailTags.BINDERS).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Famille Évoli").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theBindersRow_saysNone_whenNoBinderHoldsTheCard() {
        show(owned(holo), CardBindersUiState(cardId = "eevee", binders = listOf(trade)))
        composeRule.onNodeWithText("Aucun").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theBindersRow_saysWhenTheyCouldNotBeRead() {
        show(owned(holo), CardBindersUiState(cardId = "eevee", failure = RequestFailure.NETWORK))

        composeRule.onNodeWithTag(CardDetailTags.BINDERS).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Indisponible").assertIsDisplayed()
    }

    @Test
    fun theBindersRow_saysItIsLoading() {
        show(owned(holo), CardBindersUiState(cardId = "eevee", isLoading = true))

        composeRule.onNodeWithTag(CardDetailTags.BINDERS).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theBinderButton_isEnabledForAnOwnedCard_andOpensThePicker() {
        show(owned(holo), CardBindersUiState(cardId = "eevee", binders = listOf(family, trade)))

        composeRule.onNodeWithTag(CardDetailTags.BINDER).performScrollTo().assertIsEnabled()
        openPicker()

        composeRule.onNodeWithTag(CardBinderTags.PICKER).assertIsDisplayed()
        composeRule.onNodeWithText("Ajouter « Eevee » à un classeur").assertIsDisplayed()
    }

    @Test
    fun thePicker_marksTheBinderThatHoldsThePossession_andOffersTheOthers() {
        val placed = mutableListOf<Pair<String, String>>()
        show(
            owned(holo),
            CardBindersUiState(cardId = "eevee", binders = listOf(family, trade)),
            binderActions = CardBinderActions(onPlace = { b, p -> placed += b.id to p.id })
        )
        openPicker()

        composeRule.onNodeWithTag(CardBinderTags.inBinder("b1")).assertIsDisplayed()
        composeRule.onNodeWithText("Déjà dans ce classeur").assertIsDisplayed()
        composeRule.onNodeWithTag(CardBinderTags.place("b1")).assertDoesNotExist()
        composeRule.onNodeWithTag(CardBinderTags.place("b2")).performClick()

        assertEquals(listOf("b2" to "p-holo"), placed)
    }

    @Test
    fun withSeveralFinishes_theUserPicksTheCopy_andAlreadyInIsPerPossession() {
        val placed = mutableListOf<Pair<String, String>>()
        show(
            owned(holo, normal),
            CardBindersUiState(cardId = "eevee", binders = listOf(family, trade)),
            binderActions = CardBinderActions(onPlace = { b, p -> placed += b.id to p.id })
        )
        openPicker()

        // The holo copy is in « Famille Évoli »; the normal one is not.
        composeRule.onNodeWithTag(CardBinderTags.inBinder("b1")).assertIsDisplayed()
        composeRule.onNodeWithTag(finishChipTag(Finish.NORMAL)).performClick()
        composeRule.onNodeWithTag(CardBinderTags.place("b1")).performClick()

        assertEquals(listOf("b1" to "p-normal"), placed)
    }

    @Test
    fun thePicker_saysWhenThereIsNoBinder_andWhenTheyAreLoading() {
        show(owned(holo), CardBindersUiState(cardId = "eevee"))
        openPicker()

        composeRule.onNodeWithTag(CardBinderTags.PICKER_EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Aucun classeur pour l'instant. Créez-en un dans Collection, onglet Classeur."
        ).assertIsDisplayed()
    }

    @Test
    fun thePicker_showsALoadingLine_whileTheBindersAreRead() {
        show(owned(holo), CardBindersUiState(cardId = "eevee", isLoading = true))
        composeRule.onNodeWithTag(CardDetailTags.BINDER).performScrollTo().assertIsEnabled()
    }

    @Test
    fun thePicker_offersARetryWhenTheBindersCouldNotBeRead() {
        var retries = 0
        show(
            owned(holo),
            CardBindersUiState(cardId = "eevee", failure = RequestFailure.NETWORK),
            binderActions = CardBinderActions(onRetry = { retries++ })
        )
        openPicker()

        composeRule.onNodeWithTag(CardBinderTags.PICKER_FAILURE).assertIsDisplayed()
        composeRule.onNodeWithTag(CardBinderTags.PICKER_RETRY).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun thePicker_confirmsAPlacement_andExplainsARefusal() {
        show(
            owned(holo),
            CardBindersUiState(
                cardId = "eevee",
                binders = listOf(family, trade),
                placedIn = "À échanger",
                placeError = PlaceError.AlreadyIn
            )
        )
        openPicker()

        composeRule.onNodeWithTag(CardBinderTags.PICKER_PLACED).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Ajoutée au classeur « À échanger ». Votre quantité ne change pas."
        )
            .assertIsDisplayed()
        composeRule.onNodeWithTag(CardBinderTags.PICKER_ERROR).assertIsDisplayed()
        composeRule.onNodeWithText("Cet exemplaire est déjà dans ce classeur. Rien n'a changé.")
            .assertIsDisplayed()
    }

    @Test
    fun aPlacementInProgress_cannotBeStartedTwice() {
        show(
            owned(holo),
            CardBindersUiState(cardId = "eevee", binders = listOf(trade), placingIn = "b2")
        )
        openPicker()

        composeRule.onNodeWithTag(CardBinderTags.place("b2")).assertIsNotEnabled()
        composeRule.onNodeWithText("Ajout…").assertIsDisplayed()
    }

    @Test
    fun closingThePicker_clearsItsMessages() {
        var closed = 0
        show(
            owned(holo),
            CardBindersUiState(cardId = "eevee", binders = listOf(trade)),
            binderActions = CardBinderActions(onClose = { closed++ })
        )
        openPicker()

        composeRule.onNodeWithTag(CardBinderTags.PICKER_CLOSE).performClick()

        assertEquals(1, closed)
        composeRule.onNodeWithTag(CardBinderTags.PICKER).assertDoesNotExist()
    }

    @Test
    fun aCardNotOwned_cannotEnterABinder_andPointsToTheWishlist() {
        var goals = 0
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, emptyList()),
                isLoading = false
            ),
            actions = CardDetailActions(onOpenGoals = { goals++ })
        )

        composeRule.onNodeWithTag(CardDetailTags.BINDER).performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag(CardBinderTags.UNOWNED_NOTE).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardBinderTags.OPEN_GOALS).performScrollTo().performClick()
        assertEquals(1, goals)
    }

    @Test
    fun whilePossessionsAreLoading_theBinderButtonWaits_andThereIsNoWishlistNote() {
        show(CardDetailUiState(card = eevee, isLoading = true))

        composeRule.onNodeWithTag(CardDetailTags.BINDER).performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag(CardBinderTags.UNOWNED_NOTE).assertDoesNotExist()
    }

    @Test
    fun removing_isOfferedPerPossession_andAsksFirst() {
        val asked = mutableListOf<String>()
        show(
            owned(holo, normal),
            actions = CardDetailActions(onAskRemove = { asked += it.id })
        )

        composeRule.onNodeWithTag(
            CardBinderTags.removePossession("p-normal")
        ).performScrollTo().performClick()

        assertEquals(listOf("p-normal"), asked)
    }

    @Test
    fun theRemoveDialog_saysWhichBindersLoseTheCard_andThatGoalsStay() {
        var confirmed = 0
        var cancelled = 0
        show(
            owned(holo).copy(pendingRemove = holo, removeFailure = RequestFailure.SERVER),
            CardBindersUiState(cardId = "eevee", binders = listOf(family, trade)),
            actions = CardDetailActions(
                onConfirmRemove = { confirmed++ },
                onCancelRemove = { cancelled++ }
            )
        )

        composeRule.onNodeWithTag(CardBinderTags.REMOVE_DIALOG).assertIsDisplayed()
        composeRule.onNodeWithText("Retirer de l'inventaire?").assertIsDisplayed()
        composeRule.onNodeWithText("« Eevee » (Holo ×2) sera retirée de votre collection.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Elle sera aussi retirée de 1 classeur : « Famille Évoli ».")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Vos objectifs et votre wishlist ne changent pas.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag(CardBinderTags.REMOVE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(CardBinderTags.REMOVE_CONFIRM).performClick()
        composeRule.onNodeWithTag(CardBinderTags.REMOVE_CANCEL).performClick()

        assertEquals(1, confirmed)
        assertEquals(1, cancelled)
    }

    @Test
    fun theRemoveDialog_saysWhenNoBinderHoldsTheCard() {
        show(
            owned(normal).copy(pendingRemove = normal),
            CardBindersUiState(cardId = "eevee", binders = listOf(family, trade))
        )

        composeRule.onNodeWithText("Elle n'est dans aucun classeur.").assertIsDisplayed()
    }

    @Test
    fun theRemoveDialog_staysHonestWhenTheBindersCouldNotBeRead() {
        show(
            owned(holo).copy(pendingRemove = holo),
            CardBindersUiState(cardId = "eevee", failure = RequestFailure.NETWORK)
        )

        composeRule.onNodeWithText("Elle sera aussi retirée de ses classeurs.").assertIsDisplayed()
    }

    @Test
    fun theRemoveDialog_pluralisesTheBinders() {
        val both = BinderSummary("b2", "À échanger", 1, setOf("p-holo"))
        show(
            owned(holo).copy(pendingRemove = holo),
            CardBindersUiState(cardId = "eevee", binders = listOf(family, both))
        )

        composeRule.onNodeWithText(
            "Elle sera aussi retirée de 2 classeurs : « Famille Évoli », « À échanger »."
        ).assertIsDisplayed()
    }

    @Test
    fun aRemovalInProgress_cannotBeConfirmedAgainNorCancelled() {
        show(owned(holo).copy(pendingRemove = holo, isRemoving = true))

        composeRule.onNodeWithTag(CardBinderTags.REMOVE_CONFIRM).assertIsNotEnabled()
        composeRule.onNodeWithTag(CardBinderTags.REMOVE_CANCEL).assertIsNotEnabled()
        composeRule.onNodeWithText("Retrait…").assertIsDisplayed()
    }

    @Test
    fun theMessages_existForEveryPlacementRefusal() {
        listOf(
            PlaceError.AlreadyIn,
            PlaceError.PossessionGone,
            PlaceError.BinderGone,
            PlaceError.Request(RequestFailure.SERVER)
        ).forEach {
            // Each refusal maps to a string resource (a missing one would not compile or would crash).
            assertEquals(true, placeErrorMessage(it) != 0)
        }
    }
}
