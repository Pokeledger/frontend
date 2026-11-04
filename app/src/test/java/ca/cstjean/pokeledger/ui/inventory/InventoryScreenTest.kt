package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.common.finishChipTag
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en")
class InventoryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val holo = Possession("p1", card(), Finish.HOLO, 2)
    private val mine =
        Possession("p2", card("mine", "Pikachu des Alpes", isLocal = true), Finish.NORMAL, 12_000)

    private fun show(
        state: InventoryUiState,
        actions: InventoryActions = InventoryActions(),
        dark: Boolean = false
    ) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) { InventoryScreen(state = state, actions = actions) }
        }
    }

    @Test
    fun loading_isAnnounced() {
        show(InventoryUiState(isLoading = true))

        composeRule.onNodeWithTag(InventoryTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithText("Chargement de l'inventaire…").assertIsDisplayed()
    }

    @Test
    fun empty_inviteToAddACard() {
        show(InventoryUiState(isLoading = false))

        composeRule.onNodeWithTag(InventoryTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Votre inventaire est vide").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.ADD).assertIsDisplayed()
    }

    @Test
    fun anError_isNotTheEmptyState_andCanBeRetried() {
        var retries = 0
        show(
            InventoryUiState(isLoading = false, failure = RequestFailure.NETWORK),
            InventoryActions(onRetry = { retries++ })
        )

        composeRule.onNodeWithTag(InventoryTags.ERROR).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Impossible de joindre le serveur. Vérifiez votre connexion et réessayez."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.EMPTY).assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.RETRY).performClick()

        assertEquals(1, retries)
    }

    @Test
    fun possessions_showCardFinishAndQuantity() {
        show(InventoryUiState(items = listOf(holo), isLoading = false))

        composeRule.onNodeWithTag(InventoryTags.item("p1")).assertIsDisplayed()
        composeRule.onNodeWithText("Eevee").assertIsDisplayed()
        composeRule.onNodeWithText("133/165 · 151 · Common").assertIsDisplayed()
        composeRule.onNodeWithText("Holo").assertIsDisplayed()
        composeRule.onNodeWithText("Quantité : 2").assertIsDisplayed()
    }

    @Test
    fun aPersonalCard_isMarkedAndAllowsLargeQuantities() {
        show(InventoryUiState(items = listOf(mine), isLoading = false))

        composeRule.onNodeWithText("Pikachu des Alpes").assertIsDisplayed()
        composeRule.onNodeWithText("Quantité : 12000").assertIsDisplayed()
        composeRule.onNodeWithText("Carte personnelle").assertIsDisplayed()
    }

    @Test
    fun theButtons_callTheActions() {
        val calls = mutableListOf<String>()
        show(
            InventoryUiState(items = listOf(holo), isLoading = false, hasMore = true),
            InventoryActions(
                onAdd = { calls += "add" },
                onLoadMore = { calls += "more" },
                onEdit = { calls += "edit ${it.id}" }
            )
        )

        composeRule.onNodeWithTag(InventoryTags.ADD).performClick()
        composeRule.onNodeWithTag(InventoryTags.changeFinish("p1")).performClick()
        composeRule.onNodeWithTag(InventoryTags.MORE).performClick()

        assertEquals(listOf("add", "edit p1", "more"), calls)
    }

    @Test
    fun aLoadMoreFailure_isShownUnderTheList() {
        show(
            InventoryUiState(
                items = listOf(holo),
                isLoading = false,
                failure = RequestFailure.SERVER,
                hasMore = true
            )
        )

        composeRule.onNodeWithText("Une erreur est survenue sur le serveur. Réessayez plus tard.")
            .assertIsDisplayed()
    }

    @Test
    fun loadingMore_disablesTheButton() {
        show(
            InventoryUiState(
                items = listOf(holo),
                isLoading = false,
                hasMore = true,
                isLoadingMore = true
            )
        )

        composeRule.onNodeWithTag(InventoryTags.MORE).assertIsNotEnabled()
    }

    @Test
    fun theFinishDialog_offersTheFinishesOfTheCard() {
        val chosen = mutableListOf<Finish>()
        var dismissed = 0
        show(
            InventoryUiState(items = listOf(holo), isLoading = false, editing = holo),
            InventoryActions(onSelectFinish = { chosen += it }, onDismissEdit = { dismissed++ })
        )

        composeRule.onNodeWithText("Modifier Eevee").assertIsDisplayed()
        composeRule.onNodeWithTag(finishChipTag(Finish.NORMAL)).performClick()
        composeRule.onNodeWithTag(finishChipTag(Finish.REVERSE)).performClick()
        composeRule.onNodeWithTag(InventoryTags.DIALOG_CANCEL).performClick()

        assertEquals(listOf(Finish.NORMAL, Finish.REVERSE), chosen)
        assertEquals(1, dismissed)
    }

    @Test
    fun theFinishDialog_onlyListsAvailableFinishes_andShowsItsError() {
        val onlyHolo =
            Possession("p3", card("c", "Charizard ex", listOf(Finish.HOLO)), Finish.HOLO, 1)
        show(
            InventoryUiState(
                items = listOf(onlyHolo),
                isLoading = false,
                editing = onlyHolo,
                finishError = FinishError.NotAvailable
            )
        )

        composeRule.onNodeWithTag(finishChipTag(Finish.HOLO)).assertIsDisplayed()
        composeRule.onNodeWithTag(finishChipTag(Finish.NORMAL)).assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.DIALOG_ERROR).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Cette finition n'est pas offerte pour cette carte."
        ).assertIsDisplayed()
    }

    @Test
    fun theFinishDialogErrors_haveTheirMessage() {
        var error by mutableStateOf<FinishError>(FinishError.NotFound)
        composeRule.setContent {
            PokeLedgerTheme {
                InventoryScreen(
                    state = InventoryUiState(
                        items = listOf(holo),
                        isLoading = false,
                        editing = holo,
                        finishError = error
                    ),
                    actions = InventoryActions()
                )
            }
        }
        composeRule.onNodeWithText(
            "Cette possession n'existe plus. Aucune modification n'a été enregistrée."
        ).assertIsDisplayed()

        error = FinishError.Overflow
        composeRule.onNodeWithText(
            "Le total dépasserait la quantité maximale possible."
        ).assertIsDisplayed()

        error = FinishError.Request(RequestFailure.TOO_MANY_REQUESTS)
        composeRule.onNodeWithText("Trop de tentatives. Réessayez plus tard.").assertIsDisplayed()
    }

    @Test
    fun whileChangingTheFinish_theDialogCannotBeCancelled() {
        show(
            InventoryUiState(
                items = listOf(holo),
                isLoading = false,
                editing = holo,
                isChangingFinish = true
            )
        )

        composeRule.onNodeWithTag(InventoryTags.DIALOG_CANCEL).assertIsNotEnabled()
    }

    @Test
    fun darkTheme_rendersTheList() {
        show(InventoryUiState(items = listOf(holo), isLoading = false), dark = true)

        composeRule.onNodeWithText("Mon inventaire").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.item("p1")).assertIsDisplayed()
    }

    @Test
    fun theRoute_loadsAndShowsTheInventoryAndStartsTheAddition() {
        val repository = FakeInventoryRepository()
        repository.listResult = InventoryResult.Success(PagedResult(listOf(holo), 1, 1))
        val viewModel = InventoryViewModel(repository)
        var adds = 0
        composeRule.setContent {
            PokeLedgerTheme { InventoryRoute(onAdd = { adds++ }, viewModel = viewModel) }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag(InventoryTags.item("p1")).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.ADD).performClick()
        composeRule.onNodeWithTag(InventoryTags.changeFinish("p1")).performClick()
        composeRule.onNodeWithTag(finishChipTag(Finish.NORMAL)).performClick()
        composeRule.onNodeWithTag(InventoryTags.SAVE).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(InventoryTags.DIALOG_CANCEL).performClick()

        assertEquals(1, adds)
        assertEquals(listOf("p1" to Finish.NORMAL), repository.changes)
    }

    @Test
    fun theRoute_prefillsEditsAndBlocksInvalidQuantities() {
        val repository = FakeInventoryRepository()
        repository.listResult = InventoryResult.Success(PagedResult(listOf(holo), 1, 1))
        val viewModel = InventoryViewModel(repository)
        composeRule.setContent {
            PokeLedgerTheme { InventoryRoute(onAdd = {}, viewModel = viewModel) }
        }
        composeRule.onNodeWithTag(InventoryTags.changeFinish("p1")).performClick()
        composeRule.onNodeWithTag(InventoryTags.QUANTITY).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.QUANTITY).performTextReplacement("0")
        composeRule.onNodeWithTag(InventoryTags.SAVE).assertIsNotEnabled()
        composeRule.onNodeWithText("La quantité doit être d'au moins 1.").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.QUANTITY).performTextReplacement("8")
        composeRule.onNodeWithTag(InventoryTags.SAVE).performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(Triple("p1", Finish.HOLO, 8)), repository.updates)
    }

    @Test
    fun removal_requiresConfirmationAndCanBeCancelled() {
        val repository = FakeInventoryRepository()
        repository.listResult = InventoryResult.Success(PagedResult(listOf(holo), 1, 1))
        val viewModel = InventoryViewModel(repository)
        composeRule.setContent {
            PokeLedgerTheme { InventoryRoute(onAdd = {}, viewModel = viewModel) }
        }
        composeRule.onNodeWithTag(InventoryTags.remove("p1")).performClick()
        composeRule.onNodeWithText("Retirer cette possession?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Retirer les 2 exemplaires de Eevee (Holo) de votre inventaire? " +
                "Pour en conserver une partie, annulez et modifiez la quantité."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.REMOVE_CANCEL).performClick()
        composeRule.onNodeWithTag(InventoryTags.item("p1")).assertIsDisplayed()
        assertEquals(emptyList<String>(), repository.removals)

        repository.listResult = InventoryResult.Success(PagedResult(emptyList(), 1, 0))
        composeRule.onNodeWithTag(InventoryTags.remove("p1")).performClick()
        composeRule.onNodeWithTag(InventoryTags.REMOVE_CONFIRM).performClick()
        composeRule.onNodeWithTag(InventoryTags.EMPTY).assertIsDisplayed()
        assertEquals(listOf("p1"), repository.removals)
    }

    @Test
    fun aRemovalFailure_isDisplayedWithoutClaimingSuccess() {
        show(
            InventoryUiState(
                items = listOf(holo),
                isLoading = false,
                removing = holo,
                removeError = FinishError.Request(RequestFailure.NETWORK)
            )
        )
        composeRule.onNodeWithTag(InventoryTags.REMOVE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Impossible de joindre le serveur. Vérifiez votre connexion et réessayez."
        ).assertIsDisplayed()
    }

    @Test
    fun aPendingOrAbsentRemoval_cannotBeSubmittedAgain() {
        var state by mutableStateOf(
            InventoryUiState(isLoading = false, removing = holo, isRemoving = true)
        )
        composeRule.setContent {
            PokeLedgerTheme { InventoryScreen(state, InventoryActions()) }
        }
        composeRule.onNodeWithTag(InventoryTags.REMOVE_CANCEL).assertIsNotEnabled()
        composeRule.onNodeWithTag(InventoryTags.REMOVE_CONFIRM).assertIsNotEnabled()
        state = state.copy(isRemoving = false, removeError = FinishError.NotFound)
        composeRule.onNodeWithTag(InventoryTags.REMOVE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.REMOVE_CONFIRM).assertIsNotEnabled()
    }
}
