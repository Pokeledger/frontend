package ca.cstjean.pokeledger.ui.valuation

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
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
    fun pricesShowCurrencySourceDateFinishAndQuantity_andUnknownIsExcluded() {
        show(ValuationUiState(snapshot, isLoading = false))
        compose.onNodeWithTag(ValuationTags.TOTAL).assertIsDisplayed()
        compose.onNodeWithText("Total des prix connus : 9,00 CAD").assertIsDisplayed()
        compose.onNodeWithText(
            "Cartes sans prix : 1 · exemplaires exclus du total : 2"
        ).assertIsDisplayed()
        compose.onAllNodesWithText("Holo").assertCountEquals(2)
        compose.onNodeWithText("Source : Example source", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("2026", substring = true).assertCountEquals(2)
        compose.onNodeWithTag(ValuationTags.LIST).performScrollToNode(
            androidx.compose.ui.test.hasText("Prix inconnu · exclu du total")
        )
        compose.onNodeWithText("Prix inconnu · exclu du total").assertIsDisplayed()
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
        compose.onNodeWithText("Total des prix connus : indisponible").assertIsDisplayed()
        compose.onNodeWithText("Vaporeon").assertIsDisplayed()
        compose.onNodeWithText("Source indisponible · exclu du total").assertIsDisplayed()
        compose.onNodeWithTag(ValuationTags.EMPTY).assertDoesNotExist()
    }
}
