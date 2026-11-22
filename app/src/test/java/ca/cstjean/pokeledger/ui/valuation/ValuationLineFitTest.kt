package ca.cstjean.pokeledger.ui.valuation

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.valuation.CollectionValuation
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
import org.robolectric.annotation.GraphicsMode

/**
 * A line of the estimate on a single row (P2A26E1-205). Native graphics: the legacy mode of Robolectric
 * does not measure text, so the widths, cuts and ellipses below are only real here.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ValuationLineFitTest {
    @get:Rule
    val compose = createComposeRule()
    private val at = Instant.parse("2026-11-13T19:00:00Z")
    private val known = ValuedPossession(
        "p1", "c1", "Eevee", "151", "133", Finish.HOLO, 2,
        ReferencePrice(BigDecimal("4.50"), "Example source", at), null
    )

    private fun show(line: ValuedPossession) {
        compose.setContent {
            PokeLedgerTheme {
                ValuationScreen(
                    ValuationUiState(
                        CollectionValuation("CAD", at, line.subtotal, listOf(line)),
                        isLoading = false
                    ),
                    onBack = {},
                    onRefresh = {}
                )
            }
        }
        compose.onNodeWithTag(ValuationTags.LIST)
            .performScrollToNode(hasTestTag(ValuationTags.row(line.id)))
    }

    // Each text of a row: its content, its number of lines, whether it is cut, and whether with « … ».
    private data class RowText(
        val text: String,
        val lines: Int,
        val cut: Boolean,
        val ellipsis: Boolean
    )

    private fun rowTexts(id: String): List<RowText> = compose.onAllNodes(
        hasAnyAncestor(hasTestTag(ValuationTags.row(id))) and
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
        useUnmergedTree = true
    ).fetchSemanticsNodes().map { node ->
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.single()
        val ellipsis = layout.isLineEllipsized(0)
        RowText(
            node.config.getOrNull(SemanticsProperties.Text)?.joinToString().orEmpty(),
            layout.lineCount,
            // Cut: what is drawn is wider than the room given, or it ends with « … ».
            ellipsis || layout.multiParagraph.getLineWidth(0) > layout.size.width + 1,
            ellipsis
        )
    }

    private val longName = known.copy(
        name = "Pikachu ex de la très longue extension illustrée",
        setName = "Scarlet & Violet: Prismatic Evolutions",
        number = "179/131"
    )

    @Test
    @Config(qualifiers = "fr-w360dp-h800dp", fontScale = 2f)
    fun aLine_neverWraps_andOnlyTheNameGivesWay() {
        val line = longName.copy(
            quantity = 99,
            price = known.price?.copy(amount = BigDecimal("1234.56"))
        )
        show(line)

        val texts = rowTexts("p1")
        assertTrue(texts.size >= 3)
        texts.forEach { assertEquals("wrapped: ${it.text}", 1, it.lines) }
        // The quantity and the amount are whole; the name gives way with « … ».
        assertEquals(
            listOf(longName.name + " · Scarlet & Violet: Prismatic Evolutions · 179/131"),
            texts.filter { it.cut }.map { it.text }
        )
        assertTrue(texts.single { it.text.endsWith("221,44 CAD") }.let { !it.cut })
        // What the row cuts stays readable once unfolded.
        compose.onNodeWithTag(ValuationTags.row("p1")).performClick()
        compose.onNodeWithTag(
            ValuationTags.row("p1")
        ).assertTextContains(longName.name, substring = true)
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h800dp", fontScale = 2f)
    fun anAmountTooWideForTheRow_endsWithAnEllipsis_neverCutSilently() {
        val huge = longName.copy(
            quantity = 12_345,
            price = known.price?.copy(amount = BigDecimal("12345.67"))
        )
        show(huge)

        val texts = rowTexts("p1")
        texts.forEach { assertEquals("wrapped: ${it.text}", 1, it.lines) }
        texts.filter { it.cut }.forEach { assertTrue("cut without « … »: ${it.text}", it.ellipsis) }
        assertTrue(texts.single { it.text.endsWith("296,15 CAD") }.let { !it.cut })
        // Unfolded, the subtotal is whole.
        compose.onNodeWithTag(ValuationTags.row("p1")).performClick()
        compose.onNodeWithTag(ValuationTags.row("p1"))
            .assertTextContains("296,15 CAD", substring = true)
    }

    @Test
    @Config(qualifiers = "fr-w411dp-h891dp") // A standard phone.
    fun manyCards_holdOnScreen_inCompactLines() {
        val many = (1..30).map {
            known.copy(id = "p$it", cardId = "c$it", name = "Carte $it")
        }
        compose.setContent {
            PokeLedgerTheme {
                ValuationScreen(
                    ValuationUiState(CollectionValuation("CAD", at, null, many), isLoading = false),
                    onBack = {},
                    onRefresh = {}
                )
            }
        }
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

    private companion object {
        const val MAX_LINE_HEIGHT = 56 // The former panel took about 230 dp.
    }
}
