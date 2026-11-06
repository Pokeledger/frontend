package ca.cstjean.pokeledger.ui.card

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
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
class CardDetailScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val eevee = card()
    private val holo = Possession("p1", eevee, Finish.HOLO, 1)
    private val normal = Possession("p2", eevee, Finish.NORMAL, 1)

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
        composeRule.onNodeWithTag(CardDetailTags.BINDER).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun addingAndGoingBack_reachTheirActions() {
        var added: CatalogCard? = null
        var back = 0
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, emptyList()),
                isLoading = false
            ),
            CardDetailActions(onAdd = { added = it }, onBack = { back++ })
        )

        composeRule.onNodeWithText("0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.ADD).performScrollTo().performClick()
        composeRule.onNodeWithTag(CardDetailTags.BACK).performClick()

        assertEquals(eevee, added)
        assertEquals(1, back)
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
    fun aFailedRead_withPreviousPossessions_showsRetryAndHidesStaleFinishActions() {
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

        composeRule.onNodeWithText("Indisponible").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.ERROR).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.changeFinish("p1")).assertDoesNotExist()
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
}
