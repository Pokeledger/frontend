package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class CatalogueScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val catalogueViewModel = CatalogueViewModel()
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun extensionsCardsAndDetail_paginationAndBackKeepSearchContext() {
        setCatalogueContent()
        awaitText("151")
        rule.onNodeWithText("151").performClick()
        awaitText("Eevee")
        rule.onNodeWithText(text(R.string.catalogue_local_filters)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.catalogue_loaded_filters)).assertDoesNotExist()
        rule.onNodeWithContentDescription(text(R.string.filter_extension)).assertDoesNotExist()
        rule.onNodeWithContentDescription(artworkDescription("Eevee")).assertIsDisplayed()
        rule.onNodeWithTag("cards").performScrollToNode(hasText(text(R.string.catalogue_more)))
        rule.onNodeWithText(text(R.string.catalogue_more)).performClick()
        awaitText("Flareon")
        rule.onNodeWithContentDescription(text(R.string.catalogue_search)).performTextInput("flare")
        rule.onNodeWithText("Flareon").performClick()
        awaitArtwork("Flareon")
        rule.onNodeWithText(text(R.string.catalogue_back)).performClick()
        rule.onNodeWithContentDescription(text(R.string.catalogue_search)).assertTextEquals("flare")
        rule.onNodeWithText("Flareon").assertIsDisplayed()
        rule.onNodeWithText(text(R.string.catalogue_back)).performClick()
        rule.onNodeWithText("Prismatic Evolutions").assertIsDisplayed()
    }

    @Test
    fun emptyOfflineErrorAndRefusal_showExplicitStatesAndRetry() {
        setCatalogueContent()
        selectScenario(MockScenario.Empty)
        awaitText(text(R.string.catalogue_extensions_empty))
        rule.onNodeWithText(text(R.string.catalogue_retry)).performClick()
        awaitText(text(R.string.catalogue_extensions_empty))
        mapOf(
            MockScenario.Offline to R.string.catalogue_offline,
            MockScenario.Error to R.string.catalogue_error,
            MockScenario.Forbidden to R.string.catalogue_forbidden
        ).forEach { (scenario, errorRes) ->
            selectScenario(scenario)
            awaitText(text(errorRes))
            rule.onNodeWithText(text(R.string.catalogue_retry)).performClick()
            awaitText("151")
        }
    }

    @Test
    fun paginationAndDetailErrors_allowRetryWithoutLosingCards() {
        setCatalogueContent()
        selectScenario(MockScenario.Error)
        awaitText(text(R.string.catalogue_error))
        rule.onNodeWithText(text(R.string.catalogue_retry)).performClick()
        awaitText("151")
        rule.onNodeWithText("151").performClick()
        awaitText(text(R.string.catalogue_error))
        rule.onNodeWithText(text(R.string.catalogue_retry)).performClick()
        awaitText("Eevee")
        rule.onNodeWithTag("cards").performScrollToNode(hasText(text(R.string.catalogue_more)))
        rule.onNodeWithText(text(R.string.catalogue_more)).performClick()
        awaitText(text(R.string.catalogue_error))
        rule.onNodeWithTag("cards").performScrollToNode(hasText("Eevee"))
        rule.onNodeWithText("Eevee").assertIsDisplayed()
        rule.onNodeWithTag("cards").performScrollToNode(hasText(text(R.string.catalogue_retry)))
        rule.onNodeWithText(text(R.string.catalogue_retry)).performClick()
        awaitText("Flareon")
        rule.onNodeWithTag("cards").performScrollToNode(hasText("Eevee"))
        rule.onNodeWithText("Eevee").performClick()
        awaitText(text(R.string.catalogue_error))
        rule.onNodeWithText(text(R.string.catalogue_retry)).performClick()
        awaitArtwork("Eevee")
        rule.onNodeWithText(text(R.string.catalogue_back)).performClick()
        rule.onNodeWithText("Eevee").assertIsDisplayed()
    }

    @Test
    fun categoryFilter_andUnsupportedExpansion_areAvailable() {
        setCatalogueContent()
        awaitText("151")
        rule.onNodeWithTag("extensions").performScrollToNode(hasText(text(R.string.catalogue_more)))
        rule.onNodeWithText(text(R.string.catalogue_more)).performClick()
        awaitText(text(R.string.extension_unsupported))
        rule.onNodeWithText(text(R.string.extension_unnamed)).assertIsNotEnabled()
        rule.onNodeWithTag("extensions").performScrollToNode(hasText("151"))
        rule.onNodeWithText("151").performClick()
        awaitText("Eevee")
        rule.onNodeWithContentDescription(text(R.string.filter_category)).performClick()
        rule.onNodeWithText(text(R.string.category_trainer)).performClick()
        awaitText("Energy Sticker")
        rule.onNodeWithText("Energy Sticker").performClick()
        awaitArtwork("Energy Sticker")
    }

    @Test
    fun localFilters_applyToLoadedPagesAndCanBeCleared() {
        setCatalogueContent()
        awaitText("151")
        rule.onNodeWithText("151").performClick()
        awaitText("Eevee")
        rule.onNodeWithContentDescription(
            text(R.string.catalogue_search)
        ).performTextInput("absent")
        rule.onNodeWithText(text(R.string.catalogue_loaded_filters)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.catalogue_empty)).assertIsDisplayed()
        rule.onNodeWithContentDescription(
            text(R.string.catalogue_search)
        ).performTextReplacement("")

        rule.onNodeWithContentDescription(text(R.string.filter_rarity)).performClick()
        rule.onNodeWithText(text(CardRarity.Uncommon.labelRes)).performClick()
        rule.runOnIdle { assertEquals(CardRarity.Uncommon, catalogueViewModel.filters.rarity) }
        rule.onNodeWithContentDescription(text(R.string.filter_finish)).performClick()
        rule.onNodeWithText(text(CardFinish.Normal.labelRes)).performClick()
        rule.runOnIdle { assertEquals(CardFinish.Normal, catalogueViewModel.filters.finish) }

        rule.onNodeWithContentDescription(
            text(R.string.filter_rarity) + ": " + text(CardRarity.Uncommon.labelRes)
        ).performClick()
        rule.onNodeWithText(text(R.string.filter_all)).performClick()
        rule.runOnIdle { assertEquals(null, catalogueViewModel.filters.rarity) }
    }

    @Test
    @Config(qualifiers = "fr-night")
    fun frenchDarkMode_keepsEnglishNamesAndShowsMissingDataFallbacks() {
        setCatalogueContent(dark = true)
        selectScenario(MockScenario.MissingData)
        awaitText("151")
        rule.onNodeWithText("151").performClick()
        awaitText("Eevee")
        rule.onNodeWithText("Eevee").performClick()
        awaitText("Image indisponible")
        rule.onNodeWithTag("detail").performScrollToNode(hasText("Rareté"))
        rule.onAllNodesWithText("Indisponible").fetchSemanticsNodes().let { nodes ->
            org.junit.Assert.assertTrue(nodes.isNotEmpty())
        }
        rule.onNodeWithText("Retour").performClick()
        rule.onNodeWithContentDescription("Nom de la carte").assertIsDisplayed()
    }

    private fun selectScenario(scenario: MockScenario) {
        rule.onNodeWithContentDescription(
            text(R.string.mock_label) + ": " + currentScenarioLabel(),
            substring = false
        ).performClick()
        rule.onNodeWithText(text(scenario.labelRes)).performClick()
        currentScenario = scenario
    }

    private var currentScenario = MockScenario.Success

    private fun currentScenarioLabel(): String = text(currentScenario.labelRes)

    private fun text(resource: Int): String = context.getString(resource)

    private fun artworkDescription(name: String): String =
        context.getString(R.string.catalogue_mock_artwork, name)

    private fun awaitArtwork(name: String) {
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithContentDescription(
                artworkDescription(name)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription(artworkDescription(name)).assertIsDisplayed()
    }

    private fun awaitText(text: String) {
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun setCatalogueContent(dark: Boolean = false) {
        rule.setContent {
            PokeLedgerTheme(darkTheme = dark) {
                CatalogueScreen(model = catalogueViewModel)
            }
        }
    }
}
