package ca.cstjean.pokeledger.ui.common

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.PrintedTotalRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w411dp-h2000dp")
class PrintedTotalsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private class FakeTotals : PrintedTotalRepository {
        val known = MutableStateFlow<Map<String, Int>>(emptyMap())
        val requested = mutableListOf<String?>()
        override val totals: StateFlow<Map<String, Int>> = known
        override fun request(card: CatalogCard) {
            requested += card.setId
        }

        val knownByName = MutableStateFlow<Map<String, Int>>(emptyMap())
        val requestedNames = mutableListOf<String>()
        override val totalsByName: StateFlow<Map<String, Int>> = knownByName
        override fun requestByName(setName: String) {
            requestedNames += setName
        }
    }

    @Test
    fun aNumberWithOnlyItsExtensionName_getsTheTotalOnceCounted() {
        val totals = FakeTotals()
        composeRule.setContent {
            CompositionLocalProvider(LocalPrintedTotals provides totals) {
                Text(printedNumber("Jungle", "51").orEmpty())
            }
        }
        composeRule.onNodeWithText("51").assertExists()
        assertEquals(listOf("Jungle"), totals.requestedNames)

        totals.knownByName.value = mapOf("Jungle" to 64)
        composeRule.onNodeWithText("51/64").assertExists()
    }

    private val eevee = CatalogCard(
        id = "sv3pt5-133",
        name = "Eevee",
        collectorNumber = "133",
        setName = "151",
        category = CardCategory.POKEMON,
        rarity = "Common",
        availableFinishes = Finish.entries,
        isLocal = false,
        setId = "sv3pt5"
    )

    @Test
    fun theNumberIsShownAlone_untilTheTotalOfItsExtensionIsCounted() {
        val totals = FakeTotals()
        composeRule.setContent {
            CompositionLocalProvider(LocalPrintedTotals provides totals) {
                Text(cardReference(eevee))
            }
        }
        composeRule.onNodeWithText("151 · 133").assertExists()
        assertEquals(listOf<String?>("sv3pt5"), totals.requested)

        totals.known.value = mapOf("sv3pt5" to 165)
        composeRule.onNodeWithText("151 · 133/165").assertExists()
    }

    @Test
    fun withoutCountedTotals_theNumberIsShownAsGiven() {
        composeRule.setContent { Text(cardReference(eevee)) }
        composeRule.onNodeWithText("151 · 133").assertExists()
    }
}
