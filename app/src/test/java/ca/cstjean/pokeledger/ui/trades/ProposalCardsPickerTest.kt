package ca.cstjean.pokeledger.ui.trades

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SharedSets
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.trades.ProposalItem
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.card.CardDetailActions
import ca.cstjean.pokeledger.ui.card.CardDetailScreen
import ca.cstjean.pokeledger.ui.card.CardDetailTags
import ca.cstjean.pokeledger.ui.card.CardDetailUiState
import ca.cstjean.pokeledger.ui.card.CardDetailViewModel
import ca.cstjean.pokeledger.ui.inventory.InventoryTags
import ca.cstjean.pokeledger.ui.inventory.InventoryViewModel
import ca.cstjean.pokeledger.ui.inventory.SetInventoryViewModel
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProposalCardsPickerTest {
    @get:Rule val compose = createComposeRule()
    private val model = ProposalCardsViewModel()
    private val holo = Possession("holo", card(), Finish.HOLO, 3)
    private val normal = Possession("normal", card(), Finish.NORMAL, 2)

    @Test
    fun detailOffersOnlyProposalAction_andReturnsToOfferWithEachSelectedFinish() {
        compose.setContent {
            val state by model.state.collectAsStateWithLifecycle()
            PokeLedgerTheme {
                if (state.open) {
                    CardDetailScreen(
                        CardDetailUiState(
                            card = holo.card,
                            owned = OwnedCard(holo.card, listOf(holo, normal)),
                            isLoading = false
                        ),
                        CardDetailActions(onPropose = model::select)
                    )
                } else {
                    Column { ProposalCardsPicker(model, true) }
                }
            }
        }
        compose.onNodeWithTag(TradeTags.PICK_CARDS).performClick()
        compose.onNodeWithTag(CardDetailTags.ADD).assertDoesNotExist()
        compose.onNodeWithTag(CardDetailTags.BINDER).assertDoesNotExist()
        compose.onNodeWithTag(CardDetailTags.photo(holo.id)).assertDoesNotExist()
        compose.onNodeWithTag(CardDetailTags.remove(holo.id)).assertDoesNotExist()
        compose.onNodeWithTag("proposal_add_card").performScrollTo().performClick()
        assertFalse(model.state.value.open)
        assertEquals(listOf(ProposalItem(holo.id, 1)), model.state.value.items)
        compose.onNodeWithTag(TradeTags.PICK_CARDS).performClick()
        compose.onNodeWithTag(
            CardDetailTags.viewFinish(Finish.NORMAL)
        ).performScrollTo().performClick()
        compose.onNodeWithTag("proposal_add_card").performScrollTo().performClick()
        assertEquals(2, model.state.value.items.size)
    }

    @Test
    fun aChosenCard_givesOneToWhatIsOwned_withMinusAndPlus_andCanBeRemoved() {
        model.select(holo)
        compose.setContent { PokeLedgerTheme { Column { ProposalCardsPicker(model, true) } } }
        val less = "${TradeTags.CHOSEN_LESS}_${holo.id}"
        val more = "${TradeTags.CHOSEN_MORE}_${holo.id}"

        compose.onNodeWithTag("${TradeTags.CHOSEN_CARD}_${holo.id}").assertIsDisplayed()
        compose.onNodeWithTag(less).assertIsNotEnabled()
        compose.onNodeWithTag(more).performClick()
        compose.onNodeWithTag(more).performClick()
        compose.onNodeWithTag("${TradeTags.CHOSEN_COPIES}_${holo.id}").assertTextEquals("3")
        compose.onNodeWithTag(more).assertIsNotEnabled()
        assertEquals(listOf(ProposalItem(holo.id, 3)), model.state.value.items)
        compose.onNodeWithTag(less).performClick()
        assertEquals(listOf(ProposalItem(holo.id, 2)), model.state.value.items)

        compose.onNodeWithTag("${TradeTags.REMOVE_CARD}_${holo.id}").performClick()
        assertTrue(model.state.value.items.isEmpty())
        compose.onNodeWithTag(TradeTags.PICK_CARDS).assertIsDisplayed()
    }

    @Test
    fun draftKeepsSelectionsOnCancel_validatesStock_andDeduplicates() {
        model.select(holo)
        model.open()
        model.openCard(OwnedCard(holo.card, listOf(holo)))
        model.back()
        assertTrue(model.state.value.open)
        assertEquals(null, model.state.value.card)
        model.back()
        assertFalse(model.state.value.open)
        model.select(holo)
        assertEquals(1, model.state.value.items.size)
        for (quantity in listOf("0", "4", "999999999999999")) {
            model.quantity(holo.id, quantity)
            assertFalse(model.state.value.valid)
        }
        model.quantity(holo.id, "2")
        assertEquals(listOf(ProposalItem(holo.id, 2)), model.state.value.items)
        model.select(normal.copy(card = normal.card.copy(isLocal = true)))
        model.select(normal.copy(quantity = 0))
        assertEquals(1, model.state.value.items.size)
        model.remove(holo.id)
        assertTrue(model.state.value.items.isEmpty())
        model.select(normal)
        model.clear()
        assertTrue(model.state.value.items.isEmpty())
    }

    @Test
    fun inventoryBrowse_opensRestrictedDetail_andPreservesDraftOnReturn() {
        val repository = FakeInventoryRepository().apply {
            listResult = InventoryResult.Success(
                PagedResult(listOf(holo, normal), 1, 2)
            )
        }
        val catalog = FakeCatalogRepository()
        val inventory = InventoryViewModel(
            repository,
            SharedSets(catalog),
            InventoryChanges()
        )
        val sets = SetInventoryViewModel(repository)
        val detail = CardDetailViewModel(catalog, repository)
        compose.setContent {
            val state by model.state.collectAsStateWithLifecycle()
            PokeLedgerTheme {
                if (state.open) {
                    ProposalInventoryRoute(model, inventory, sets, detail)
                } else {
                    Column { ProposalCardsPicker(model, true) }
                }
            }
        }
        compose.onNodeWithTag(TradeTags.PICK_CARDS).performClick()
        compose.onNodeWithTag(
            InventoryTags.ADD
        ).assertDoesNotExist()
        compose.onNodeWithTag(
            InventoryTags.VIEW_CARD
        ).performClick()
        compose.onNodeWithTag(
            InventoryTags.card(holo.card.id)
        ).performClick()
        compose.onNodeWithTag("proposal_add_card").performScrollTo().performClick()
        assertEquals(listOf(ProposalItem(holo.id, 1)), model.state.value.items)
        compose.onNodeWithTag(TradeTags.PICK_CARDS).performClick()
        compose.onNodeWithTag(
            InventoryTags.card(holo.card.id)
        ).performClick()
        compose.runOnIdle { model.back() }
        compose.onNodeWithTag(
            InventoryTags.SEARCH
        ).assertExists()
        compose.runOnIdle { model.back() }
        assertEquals(listOf(ProposalItem(holo.id, 1)), model.state.value.items)
        assertTrue(repository.additions.isEmpty())
        assertTrue(repository.updates.isEmpty())
    }

    @Test
    fun personalCardCannotBeAddedToProposal() {
        val local = holo.copy(card = holo.card.copy(isLocal = true))
        compose.setContent {
            PokeLedgerTheme {
                CardDetailScreen(
                    CardDetailUiState(
                        card = local.card,
                        owned = OwnedCard(local.card, listOf(local)),
                        isLoading = false
                    ),
                    CardDetailActions(onPropose = model::select)
                )
            }
        }
        compose.onNodeWithTag("proposal_add_card").performScrollTo().assertIsNotEnabled()
    }
}
