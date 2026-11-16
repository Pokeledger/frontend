package ca.cstjean.pokeledger.ui.card

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.RemoveResult
import ca.cstjean.pokeledger.ui.addcard.FakeCardPhotoRepository
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.binders.CardBindersViewModel
import ca.cstjean.pokeledger.ui.binders.FakeBinderRepository
import ca.cstjean.pokeledger.ui.common.finishChipTag
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "fr")
class CardDetailScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val eevee = card()
    private val holo = Possession("p1", eevee, Finish.HOLO, 1)
    private val normal = Possession("p2", eevee, Finish.NORMAL, 1)
    private val bindersViewModel = CardBindersViewModel(FakeBinderRepository())
    private val photoViewModel = CardPhotoViewModel(FakeCardPhotoRepository(), SavedStateHandle())

    private fun show(state: CardDetailUiState, actions: CardDetailActions = CardDetailActions()) {
        composeRule.setContent { PokeLedgerTheme { CardDetailScreen(state, actions) } }
    }

    @Test
    fun theCard_showsItsDetailsAndWhatIsOwned() {
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, listOf(normal, holo)),
                isLoading = false
            )
        )

        composeRule.onNodeWithText("Fiche de la carte").assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.NAME).assertIsDisplayed()
        composeRule.onNodeWithText("151 · 133/165").assertIsDisplayed()
        composeRule.onNodeWithText("Commune").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("2 (Normale ×1, Holo ×1)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.BINDER).performScrollTo().assertIsEnabled()
    }

    @Test
    fun adding_reachesItsAction() {
        var added: CatalogCard? = null
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, emptyList()),
                isLoading = false
            ),
            CardDetailActions(onAdd = { card, _ -> added = card })
        )

        composeRule.onNodeWithText("0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.ADD).performScrollTo().performClick()

        assertEquals(eevee, added)
    }

    @Test
    fun aPossession_opensTheFinishChoice_andItsError() {
        var edited: Possession? = null
        var chosen: Finish? = null
        var dismissed = 0
        val actions = CardDetailActions(
            onEdit = { edited = it },
            onSelectFinish = { chosen = it },
            onDismissEdit = { dismissed++ }
        )
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, listOf(holo)),
                isLoading = false,
                editing = holo,
                finishError = FinishError.Overflow
            ),
            actions
        )

        composeRule.onNodeWithTag(CardDetailTags.DIALOG_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(finishChipTag(Finish.REVERSE)).performClick()
        composeRule.onNodeWithTag(CardDetailTags.DIALOG_CANCEL).performClick()
        assertEquals(Finish.REVERSE, chosen)
        assertEquals(1, dismissed)
        assertEquals(null, edited)
    }

    @Test
    fun theChangeButton_ofEachPossession_editsIt() {
        var edited: Possession? = null
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, listOf(holo)),
                isLoading = false
            ),
            CardDetailActions(onEdit = { edited = it })
        )

        composeRule.onNodeWithTag(CardDetailTags.COPIES).performScrollTo()
        composeRule.onNodeWithTag(
            CardDetailTags.changeFinish("p1")
        ).performScrollTo().performClick()
        assertEquals(holo, edited)
    }

    @Test
    fun everyFinishError_hasAMessage() {
        listOf(
            FinishError.NotAvailable,
            FinishError.NotFound,
            FinishError.Request(RequestFailure.NETWORK)
        ).let { errors ->
            var state by mutableStateOf(
                CardDetailUiState(card = eevee, editing = holo, isChangingFinish = true)
            )
            composeRule.setContent {
                PokeLedgerTheme { CardDetailScreen(state, CardDetailActions()) }
            }
            errors.forEach { error ->
                state = state.copy(finishError = error)
                composeRule.onNodeWithTag(CardDetailTags.DIALOG_ERROR).assertIsDisplayed()
            }
        }
    }

    @Test
    fun aFailedRead_withConfirmedPossessions_showsRetryAndTheUpdatedCopies() {
        var retries = 0
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, listOf(holo)),
                isLoading = false,
                failure = RequestFailure.NETWORK
            ),
            CardDetailActions(onRetry = { retries++ })
        )

        composeRule.onNodeWithText("1 (Holo ×1)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.ERROR).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.COPIES).performScrollTo()
        composeRule.onNodeWithTag(CardDetailTags.changeFinish("p1"))
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.RETRY).performScrollTo().performClick()
        assertEquals(1, retries)
    }

    @Test
    fun loadingErrorAndNotFound_areDistinct() {
        var retries = 0
        var state by mutableStateOf(CardDetailUiState())
        composeRule.setContent {
            PokeLedgerTheme { CardDetailScreen(state, CardDetailActions(onRetry = { retries++ })) }
        }

        composeRule.onNodeWithTag(CardDetailTags.LOADING).assertIsDisplayed()
        state = CardDetailUiState(isLoading = false, failure = RequestFailure.NETWORK)
        composeRule.onNodeWithTag(CardDetailTags.RETRY).performClick()
        assertEquals(1, retries)
        state = CardDetailUiState(isLoading = false, notFound = true)
        composeRule.onNodeWithTag(CardDetailTags.NOT_FOUND).assertIsDisplayed()
        state = CardDetailUiState(card = card(isLocal = true), failure = RequestFailure.SERVER)
        composeRule.onNodeWithText("Indisponible").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Carte personnelle").assertIsDisplayed()
        state = CardDetailUiState(card = eevee.copy(rarity = null))
        composeRule.onNodeWithText("Inconnue").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun editingRoute_prefillsValuesAndBlocksInvalidQuantities() {
        val inventory = FakeInventoryRepository()
        inventory.listResult = InventoryResult.Success(PagedResult(listOf(holo), 1, 1))
        val viewModel = CardDetailViewModel(FakeCatalogRepository(), inventory)
        viewModel.open("eevee", eevee)
        composeRule.setContent {
            PokeLedgerTheme {
                CardDetailRoute(
                    viewModel,
                    bindersViewModel,
                    photoViewModel,
                    onAdd = { _, _ -> },
                    onOpenGoals = {}
                )
            }
        }
        composeRule.onNodeWithTag(CardDetailTags.COPIES).performScrollTo()
        composeRule.onNodeWithTag(
            CardDetailTags.changeFinish("p1")
        ).performScrollTo().performClick()
        composeRule.onNodeWithText("Modifier Eevee").assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.QUANTITY).performTextReplacement("0")
        composeRule.onNodeWithTag(CardDetailTags.SAVE).assertIsNotEnabled()
        composeRule.onNodeWithText("La quantité doit être d'au moins 1.").assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.QUANTITY).performTextReplacement("8")
        composeRule.onNodeWithTag(CardDetailTags.SAVE).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(Triple("p1", Finish.HOLO, 8)), inventory.updates)
    }

    @Test
    fun removalRoute_requiresConfirmationAndCanBeCancelled() {
        val inventory = FakeInventoryRepository()
        inventory.listResult = InventoryResult.Success(PagedResult(listOf(holo), 1, 1))
        val viewModel = CardDetailViewModel(FakeCatalogRepository(), inventory)
        viewModel.open("eevee", eevee)
        composeRule.setContent {
            PokeLedgerTheme {
                CardDetailRoute(
                    viewModel,
                    bindersViewModel,
                    photoViewModel,
                    onAdd = { _, _ -> },
                    onOpenGoals = {}
                )
            }
        }
        composeRule.onNodeWithTag(CardDetailTags.COPIES).performScrollTo()
        composeRule.onNodeWithTag(CardDetailTags.remove("p1")).performScrollTo().performClick()
        composeRule.onNodeWithText("Retirer cette possession?").assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.REMOVE_CANCEL).performClick()
        composeRule.onNodeWithText("1 (Holo ×1)").performScrollTo().assertIsDisplayed()
        assertEquals(emptyList<String>(), inventory.removals)
        inventory.listResult = InventoryResult.Success(PagedResult(emptyList(), 1, 0))
        composeRule.onNodeWithTag(CardDetailTags.COPIES).performScrollTo()
        composeRule.onNodeWithTag(CardDetailTags.remove("p1")).performScrollTo().performClick()
        composeRule.onNodeWithTag(CardDetailTags.REMOVE_CONFIRM).performClick()
        composeRule.onNodeWithText("0").performScrollTo().assertIsDisplayed()
        assertEquals(listOf("p1"), inventory.removals)
    }

    @Test
    fun aRemovalFailure_isShownWithoutClaimingSuccess() {
        val inventory = FakeInventoryRepository()
        inventory.listResult = InventoryResult.Success(PagedResult(listOf(holo), 1, 1))
        inventory.removeResult = RemoveResult.Failed(RequestFailure.NETWORK)
        val viewModel = CardDetailViewModel(FakeCatalogRepository(), inventory)
        viewModel.open("eevee", eevee)
        composeRule.setContent {
            PokeLedgerTheme {
                CardDetailRoute(
                    viewModel,
                    bindersViewModel,
                    photoViewModel,
                    onAdd = { _, _ -> },
                    onOpenGoals = {}
                )
            }
        }
        composeRule.onNodeWithTag(CardDetailTags.COPIES).performScrollTo()
        composeRule.onNodeWithTag(CardDetailTags.remove("p1")).performScrollTo().performClick()
        composeRule.onNodeWithTag(CardDetailTags.REMOVE_CONFIRM).performClick()
        composeRule.onNodeWithTag(CardDetailTags.REMOVE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Impossible de joindre le serveur. Vérifiez votre connexion et réessayez."
        ).assertIsDisplayed()
    }

    @Test
    fun aPendingOrAbsentRemoval_cannotBeSubmittedAgain() {
        var state by mutableStateOf(
            CardDetailUiState(card = eevee, isLoading = false, removing = holo, isRemoving = true)
        )
        composeRule.setContent { PokeLedgerTheme { CardDetailScreen(state, CardDetailActions()) } }
        composeRule.onNodeWithTag(CardDetailTags.REMOVE_CANCEL).assertIsNotEnabled()
        composeRule.onNodeWithTag(CardDetailTags.REMOVE_CONFIRM).assertIsNotEnabled()
        state = state.copy(isRemoving = false, removeError = FinishError.NotFound)
        composeRule.onNodeWithTag(CardDetailTags.REMOVE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.REMOVE_CONFIRM).assertIsNotEnabled()
    }
}
