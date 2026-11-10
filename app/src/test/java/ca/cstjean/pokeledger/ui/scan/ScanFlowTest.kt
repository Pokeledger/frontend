package ca.cstjean.pokeledger.ui.scan

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.MatchQuery
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.scan.OcrLine
import ca.cstjean.pokeledger.ui.addcard.AddCardRoute
import ca.cstjean.pokeledger.ui.addcard.AddCardStart
import ca.cstjean.pokeledger.ui.addcard.AddCardTags
import ca.cstjean.pokeledger.ui.addcard.AddCardViewModel
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.common.finishChipTag
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The whole journey of the story, with the real ViewModels and screens and fake services: the scan
 * hands a reading to the match service, the user picks a card, and only the confirmation adds it.
 */
@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en")
class ScanFlowTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val catalog = FakeCatalogRepository()
    private val inventory = FakeInventoryRepository()
    private val scanModel = ScanViewModel(catalog)
    private val reading = listOf(
        OcrLine("Eevee", 0.05f, 0.04f),
        OcrLine("133/165", 0.95f, 0.02f)
    )
    private val eevee = card("eevee", "Eevee")

    private var onScan by mutableStateOf(true)
    private var addModel: AddCardViewModel? = null
    private var pickedCard: CatalogCard? = null
    private var pickedQuery = ""
    private var added = 0
    private var addClosed = 0

    private fun matchesOf(vararg cards: CatalogCard) =
        SearchResult.Success(PagedResult(cards.toList(), 1, cards.size))

    private fun show() {
        composeRule.setContent {
            PokeLedgerTheme {
                if (onScan) {
                    ScanScreen(
                        state = scanModel.state.collectAsState().value,
                        actions = ScanActions(
                            onRetry = scanModel::retryMatch,
                            onLoadMore = scanModel::loadMore,
                            onScanAgain = scanModel::scanAgain,
                            onCapture = {
                                if (scanModel.beginCapture()) scanModel.onRecognized(reading)
                            },
                            onSelect = { card ->
                                pickedCard = card
                                pickedQuery = ""
                                addModel = AddCardViewModel(catalog, inventory, SavedStateHandle())
                                onScan = false
                            },
                            onManualSearch = {
                                pickedQuery = scanModel.state.value.reading?.name.orEmpty()
                                addModel = AddCardViewModel(catalog, inventory, SavedStateHandle())
                                onScan = false
                            }
                        ),
                        camera = { Box(it) { Text("camera") } }
                    )
                } else {
                    AddCardRoute(
                        flowId = 1,
                        onClose = {
                            addClosed++
                            onScan = true
                        },
                        onAdded = { added++ },
                        start = AddCardStart(pickedCard, pickedQuery),
                        viewModel = addModel!!
                    )
                }
            }
        }
        scanModel.onPermissionResult(granted = true, canAskAgain = true)
        composeRule.waitForIdle()
    }

    private fun scanAndPick(id: String = "eevee") {
        composeRule.onNodeWithTag(ScanTags.CAPTURE).performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ScanTags.candidate(id)).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun scanningAndPicking_addsNothingUntilTheConfirmation() {
        catalog.matchResult = matchesOf(eevee)
        inventory.addResult = AddResult.Success(Possession("p1", eevee, Finish.HOLO, 3))
        show()

        scanAndPick()

        assertEquals(listOf(MatchQuery("Eevee", "133/165", null) to 1), catalog.matched)
        assertTrue(inventory.additions.isEmpty())
        composeRule.onNodeWithTag(AddCardTags.CONFIRM).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag(finishChipTag(Finish.HOLO)).performScrollTo().performClick()
        composeRule.onNodeWithTag(AddCardTags.PLUS).performScrollTo().performClick()
        composeRule.onNodeWithTag(AddCardTags.PLUS).performClick()
        composeRule.onNodeWithTag(AddCardTags.CONFIRM).performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(
            listOf(FakeInventoryRepository.Addition("eevee", Finish.HOLO, 3)),
            inventory.additions
        )
        assertEquals(1, added)
    }

    @Test
    fun aDoubleTapOnConfirm_addsOnlyOnce() {
        catalog.matchResult = matchesOf(eevee)
        inventory.addResult = AddResult.Success(Possession("p1", eevee, Finish.NORMAL, 1))
        inventory.holdAdd()
        show()
        scanAndPick()

        composeRule.onNodeWithTag(AddCardTags.CONFIRM).performScrollTo().performClick()
        composeRule.onNodeWithTag(AddCardTags.CONFIRM).performClick()
        inventory.answerAdd(AddResult.Success(Possession("p1", eevee, Finish.NORMAL, 1)))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(AddCardTags.CONFIRM).performClick()
        composeRule.waitForIdle()

        assertEquals(1, inventory.additions.size)
        assertEquals(1, added)
    }

    @Test
    fun cancelling_afterPicking_goesBackToTheCandidates_andAddsNothing() {
        catalog.matchResult = matchesOf(eevee, card("eevee2", "Eevee"))
        show()
        scanAndPick()

        composeRule.onNodeWithTag(AddCardTags.CHANGE_CARD).performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(1, addClosed)
        assertTrue(inventory.additions.isEmpty())
        composeRule.onNodeWithTag(
            ScanTags.candidate("eevee2")
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun noMatch_neverAddsAnything_andPrefillsTheManualSearchWithTheReadName() {
        catalog.matchResult = SearchResult.Success(PagedResult(emptyList(), 1, 0))
        show()

        composeRule.onNodeWithTag(ScanTags.CAPTURE).performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ScanTags.NO_MATCH).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(ScanTags.MANUAL).performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(inventory.additions.isEmpty())
        assertEquals("Eevee", addModel!!.state.value.query)
        assertEquals("Eevee", catalog.searches.last().first)
        // The criteria can still be corrected.
        composeRule.onNodeWithTag(AddCardTags.QUERY).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aFailedMatch_addsNothing_andCanBeRetried() {
        catalog.matchResult = SearchResult.Failed(RequestFailure.NETWORK)
        show()

        composeRule.onNodeWithTag(ScanTags.CAPTURE).performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ScanTags.FAILURE).performScrollTo().assertIsDisplayed()
        catalog.matchResult = matchesOf(eevee)
        composeRule.onNodeWithTag(ScanTags.RETRY).performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(ScanTags.candidate("eevee")).performScrollTo().assertIsDisplayed()
        assertTrue(inventory.additions.isEmpty())
        assertNull(addModel)
    }
}
