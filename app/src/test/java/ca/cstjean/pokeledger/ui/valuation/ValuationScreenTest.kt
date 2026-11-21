package ca.cstjean.pokeledger.ui.valuation

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.valuation.CollectionValuation
import ca.cstjean.pokeledger.domain.valuation.MissingPriceReason
import ca.cstjean.pokeledger.domain.valuation.ReferencePrice
import ca.cstjean.pokeledger.domain.valuation.ValuedPossession
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import java.math.BigDecimal
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w411dp-h2000dp")
class ValuationScreenTest {
    @get:Rule
    val compose = createComposeRule()
    private val at = Instant.parse("2026-11-13T19:00:00Z")
    private val known = ValuedPossession(
        "p1", "c1", "Eevee", "151", "133", Finish.HOLO, 2,
        ReferencePrice(BigDecimal("4.50"), "Example source", at), null
    )
    private val unknown = known.copy(
        id = "p2",
        cardId = "c2",
        name = "Vaporeon",
        price = null,
        missingReason = MissingPriceReason.UNKNOWN
    )
    private val snapshot =
        CollectionValuation("CAD", at, BigDecimal("9.00"), listOf(known, unknown))

    private fun show(state: ValuationUiState, refresh: () -> Unit = {}, back: () -> Unit = {}) {
        compose.setContent {
            PokeLedgerTheme { ValuationScreen(state, back, refresh) }
        }
    }

    @Test
    fun theSummary_showsTheTotal_whatItCounts_andWhatItLeavesOut() {
        show(ValuationUiState(snapshot, isLoading = false))
        compose.onNodeWithTag(ValuationTags.TOTAL).assertTextContains("9,00 CAD")
        compose.onNodeWithText("Total des prix connus").assertIsDisplayed()
        compose.onNodeWithTag(ValuationTags.PRICED).assertTextContains("2")
        compose.onNodeWithTag(ValuationTags.UNPRICED)
            .assertTextContains("2")
            .assertTextContains("Cartes sans prix : 1")
    }

    @Test
    fun aLine_holdsNameFinishSetQuantityAndSubtotal_andUnfoldsItsSourceAndDate() {
        show(ValuationUiState(snapshot, isLoading = false))
        compose.onNodeWithTag(ValuationTags.row("p1"))
            .assertTextContains("Eevee · 151 · 133")
            .assertContentDescriptionContains("Holo")
            .assertTextContains("×2")
            .assertTextContains("9,00 CAD")
        compose.onNodeWithTag(ValuationTags.details("p1"), useUnmergedTree = true)
            .assertDoesNotExist()

        compose.onNodeWithTag(ValuationTags.row("p1")).performClick()

        compose.onNodeWithTag(ValuationTags.row("p1"))
            .assertTextContains("Eevee · Holo · 151 · 133 · ×2")
            .assertTextContains("Prix unitaire estimé : 4,50 CAD")
            .assertTextContains("Sous-total estimé : 9,00 CAD")
            .assertTextContains("Source : Example source", substring = true)
            .assertTextContains("2026", substring = true)
    }

    @Test
    fun anUnknownPrice_isSaid_neverZero_andUnfoldsWhyItIsExcluded() {
        show(ValuationUiState(snapshot, isLoading = false))
        compose.onNodeWithTag(ValuationTags.row("p2")).assertTextContains("Prix inconnu")
        compose.onNodeWithTag(ValuationTags.row("p2")).performClick()
        compose.onNodeWithTag(ValuationTags.row("p2"))
            .assertTextContains("Prix inconnu · exclu du total")
    }

    @Test
    fun theFilter_keepsPricedOrUnpricedLines_andSaysWhenNoneIsLeft() {
        show(ValuationUiState(snapshot, isLoading = false))
        compose.onNodeWithTag(ValuationTags.filter(ValuationFilter.ALL)).assertIsSelected()
        compose.onNodeWithText("Sans prix (1)").performClick()
        compose.onNodeWithTag(ValuationTags.row("p2")).assertIsDisplayed()
        compose.onNodeWithTag(ValuationTags.row("p1")).assertDoesNotExist()

        compose.onNodeWithText("Avec prix (1)").performClick()
        compose.onNodeWithTag(ValuationTags.row("p1")).assertIsDisplayed()
        compose.onNodeWithTag(ValuationTags.row("p2")).assertDoesNotExist()
    }

    @Test
    fun aFilterWithNoLine_saysSo() {
        show(ValuationUiState(snapshot.copy(items = listOf(known)), isLoading = false))
        compose.onNodeWithTag(ValuationTags.filter(ValuationFilter.UNPRICED)).performClick()
        compose.onNodeWithTag(ValuationTags.FILTER_NONE).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-w411dp-h891dp") // A standard phone.
    fun manyCards_holdOnScreen_inCompactLines() {
        val many = (1..30).map {
            known.copy(id = "p$it", cardId = "c$it", name = "Carte $it")
        }
        show(ValuationUiState(snapshot.copy(items = many), isLoading = false))
        // The summary, the controls and the first lines are seen without scrolling.
        compose.onNodeWithTag(ValuationTags.TOTAL).assertIsDisplayed()
        compose.onNodeWithTag(ValuationTags.filter(ValuationFilter.ALL)).assertIsDisplayed()
        compose.onNodeWithTag(ValuationTags.row("p1")).assertIsDisplayed()
        // One line is a single row of text, not a panel: about fifteen lines per screen once scrolled.
        val height = compose.onNodeWithTag(ValuationTags.row("p1")).fetchSemanticsNode()
            .boundsInRoot.height
        val maxHeight = with(compose.density) { MAX_LINE_HEIGHT.dp.toPx() }
        assertTrue("line height $height px > $maxHeight px", height <= maxHeight)
        // The controls stay on screen while the list scrolls down to the last line.
        compose.onNodeWithTag(
            ValuationTags.LIST
        ).performScrollToNode(hasTestTag(ValuationTags.row("p30")))
        compose.onNodeWithTag(ValuationTags.row("p30")).assertIsDisplayed()
        compose.onNodeWithTag(ValuationTags.filter(ValuationFilter.ALL)).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-w411dp-h891dp", fontScale = 2f)
    fun aLargeFont_keepsTheTotalAndTheLinesReadable() {
        show(ValuationUiState(snapshot, isLoading = false))
        compose.onNodeWithTag(ValuationTags.TOTAL).assertIsDisplayed()
        compose.onNodeWithTag(
            ValuationTags.LIST
        ).performScrollToNode(hasTestTag(ValuationTags.row("p2")))
        compose.onNodeWithTag(ValuationTags.row("p2")).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h800dp", fontScale = 2f)
    fun aLine_neverWraps_evenWithALongNameAndALargeFont() {
        val long = known.copy(
            name = "Pikachu ex de la très longue extension illustrée",
            setName = "Scarlet & Violet: Prismatic Evolutions",
            number = "179/131",
            quantity = 12_345,
            price = known.price?.copy(amount = BigDecimal("12345.67"))
        )
        show(ValuationUiState(snapshot.copy(items = listOf(long)), isLoading = false))
        compose.onNodeWithTag(
            ValuationTags.LIST
        ).performScrollToNode(hasTestTag(ValuationTags.row("p1")))

        val texts = compose.onAllNodes(
            hasAnyAncestor(hasTestTag(ValuationTags.row("p1"))) and
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true
        ).fetchSemanticsNodes()
        assertTrue(texts.size >= 3)
        texts.forEach { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            assertEquals(
                "wrapped: ${node.config.getOrNull(SemanticsProperties.Text)}",
                1,
                layouts.single().lineCount
            )
        }
        // What the row cuts stays readable once unfolded.
        compose.onNodeWithTag(ValuationTags.row("p1")).performClick()
        compose.onNodeWithTag(ValuationTags.row("p1"))
            .assertTextContains(
                "Pikachu ex de la très longue extension illustrée",
                substring = true
            )
    }

    @Test
    fun backAndRefreshRemainAvailable_andFailedRefreshMarksOldAmountsAsStale() {
        var refreshed = 0
        var backed = 0
        show(
            ValuationUiState(snapshot, isLoading = false, failure = RequestFailure.NETWORK),
            refresh = { refreshed++ },
            back = { backed++ }
        )
        compose.onNodeWithTag(ValuationTags.STALE).assertIsDisplayed()
        compose.onNodeWithTag(ValuationTags.RETRY).performClick()
        compose.onNodeWithTag(ValuationTags.REFRESH).performClick()
        compose.onNodeWithTag(ValuationTags.BACK).performClick()
        assertEquals(2, refreshed)
        assertEquals(1, backed)
    }

    @Test
    fun loadingIsNotEmpty() {
        show(ValuationUiState())
        compose.onNodeWithTag(ValuationTags.LOADING).assertIsDisplayed()
        compose.onNodeWithTag(ValuationTags.EMPTY).assertDoesNotExist()
    }

    @Test
    fun emptyCollectionIsNotAnErrorOrAZeroValuation() {
        show(ValuationUiState(snapshot.copy(items = emptyList(), total = null), isLoading = false))
        compose.onNodeWithTag(ValuationTags.EMPTY).assertIsDisplayed()
        compose.onNodeWithTag(ValuationTags.TOTAL).assertDoesNotExist()
        compose.onNodeWithTag(ValuationTags.ERROR).assertDoesNotExist()
    }

    @Test
    fun aPriceSourceOutageDoesNotHideTheCardsOrShowZero() {
        val missing = unknown.copy(missingReason = MissingPriceReason.SOURCE_UNAVAILABLE)
        show(
            ValuationUiState(
                snapshot.copy(items = listOf(missing), total = null),
                isLoading = false
            )
        )
        compose.onNodeWithTag(ValuationTags.TOTAL).assertTextContains("Indisponible")
        compose.onNodeWithTag(ValuationTags.row("p2"))
            .assertTextContains("Vaporeon", substring = true)
            .assertTextContains("Source indisponible")
        compose.onNodeWithTag(ValuationTags.EMPTY).assertDoesNotExist()
    }

    private companion object {
        const val MAX_LINE_HEIGHT = 56 // The former panel took about 230 dp.
    }
}
