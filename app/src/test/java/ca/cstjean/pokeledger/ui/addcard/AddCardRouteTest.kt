package ca.cstjean.pokeledger.ui.addcard

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.TestBack
import ca.cstjean.pokeledger.ui.common.finishChipTag
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The route wires every screen action to the ViewModel: the whole flow, with fake repositories. */
@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "fr")
class AddCardRouteTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val back = TestBack()

    private val catalog = FakeCatalogRepository()
    private val inventory = FakeInventoryRepository()
    private val viewModel = AddCardViewModel(catalog, inventory, SavedStateHandle())
    private var added = 0
    private var closed = 0

    private fun show() {
        composeRule.setContent {
            PokeLedgerTheme {
                back.Provide {
                    AddCardRoute(flowId = 1, onClose = {
                        closed++
                    }, onAdded = { added++ }, viewModel = viewModel)
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun pickingACard_choosingTheFinishAndTheQuantity_addsIt() {
        inventory.addResult = AddResult.Success(Possession("p1", card(), Finish.HOLO, 12_000))
        show()

        composeRule.onNodeWithTag(AddCardTags.QUERY).performTextInput("eev")
        composeRule.onNodeWithTag(AddCardTags.SEARCH).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(AddCardTags.card("eevee")).performScrollTo().performClick()
        composeRule.onNodeWithTag(finishChipTag(Finish.HOLO)).performScrollTo().performClick()
        composeRule.onNodeWithTag(
            AddCardTags.QUANTITY
        ).performScrollTo().performTextReplacement("12000")
        composeRule.onNodeWithTag(AddCardTags.CONFIRM).performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("" to 1, catalog.searches.first())
        assertTrue(catalog.searches.all { it == ("" to 1) || it == ("eev" to 1) })
        assertEquals(
            listOf(FakeInventoryRepository.Addition("eevee", Finish.HOLO, 12_000)),
            inventory.additions
        )
        assertEquals(1, added)
        assertEquals(0, closed)
    }

    @Test
    fun theStepper_changesTheQuantity() {
        show()
        viewModel.selectCard(card())
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(AddCardTags.PLUS).performScrollTo().performClick()
        composeRule.onNodeWithTag(AddCardTags.PLUS).performScrollTo().performClick()
        composeRule.onNodeWithTag(AddCardTags.MINUS).performScrollTo().performClick()

        assertEquals("2", viewModel.state.value.quantityText)
    }

    @Test
    fun theSystemBack_goesBackThenLeavesTheFlow() {
        show()
        viewModel.selectCard(card())
        composeRule.waitForIdle()

        composeRule.runOnIdle { back.press() }
        composeRule.onNodeWithText("Rechercher par nom").assertIsDisplayed()
        assertEquals(0, closed)
        composeRule.runOnIdle { back.press() }

        assertEquals(1, closed)
    }

    @Test
    fun anAbsentCard_isVerifiedThenCreatedAsAPersonalCard() {
        show()

        composeRule.onNodeWithTag(AddCardTags.MANUAL_OPEN).performScrollTo().performClick()
        composeRule.onNodeWithTag(AddCardTags.MANUAL_NAME).performTextInput("Pikachu des Alpes")
        composeRule.onNodeWithTag(AddCardTags.MANUAL_NUMBER).performTextInput("25")
        // A3.8: the extension to verify against is required (chosen here directly).
        composeRule.runOnIdle { viewModel.onManualSetChange("sv3pt5") }
        composeRule.onNodeWithTag(AddCardTags.MANUAL_SUBMIT).performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(viewModel.state.value.selected!!.isLocal)
        composeRule.onNodeWithText("Carte personnelle").assertIsDisplayed()
        assertEquals("Pikachu des Alpes", inventory.created.single().first.name)
    }
}
