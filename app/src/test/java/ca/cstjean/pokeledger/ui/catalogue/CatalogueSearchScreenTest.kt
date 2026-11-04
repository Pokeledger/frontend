package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class CatalogueSearchScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val catalogue = CatalogueViewModel()
    private val search = CatalogueSearchViewModel()
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun nameSearch_opensDetailAndKeepsResultsOnBack() {
        setContent()
        awaitText("151")
        input(R.string.search_hint_name).performTextInput("eevee")
        awaitText("151 · 133/165")
        showPromo()
        rule.onNodeWithTag("search-results").performScrollToNode(hasText("151 · 133/165"))
        rule.onNodeWithText("151 · 133/165").performClick()
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithTag("detail").fetchSemanticsNodes().isNotEmpty()
        }
        awaitText(artwork("Eevee"), description = true)
        rule.onNodeWithText(text(R.string.catalogue_back)).performClick()
        input(R.string.search_hint_name).assertTextEquals("eevee")
        showPromo()
        rule.onNodeWithText(text(R.string.search_reset)).performClick()
        rule.onNodeWithTag("extensions").assertIsDisplayed()
    }

    @Test
    fun pokedexNumber_validatesThenFindsEveryCandidate() {
        setContent()
        awaitText("151")
        rule.onNodeWithText(text(R.string.search_field_pokedex)).performClick()
        val error = context.getString(R.string.search_error_pokedex, MAX_POKEDEX_NUMBER)
        input(R.string.search_hint_pokedex).performTextInput("abc")
        awaitText(error)
        input(R.string.search_hint_pokedex).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Error, error)
        )
        input(R.string.search_hint_pokedex).performTextClearance()
        input(R.string.search_hint_pokedex).performTextInput("133")
        awaitText("151 · 133/165")
        showPromo()
    }

    @Test
    fun filters_combineAndReset() {
        setContent()
        awaitText("151")
        rule.onNodeWithContentDescription(text(R.string.filter_extension)).performClick()
        rule.onAllNodesWithText("151").onLast().performClick()
        awaitText("151 · 133/165")
        rule.onNodeWithContentDescription(text(R.string.filter_category)).performClick()
        rule.onNodeWithText(text(R.string.category_trainer)).performClick()
        awaitText("Energy Sticker")
        assertTrue(rule.onAllNodesWithText("Eevee").fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText(text(R.string.search_reset)).performClick()
        rule.onNodeWithContentDescription(text(R.string.filter_extension)).assertIsDisplayed()
        rule.onNodeWithContentDescription(text(R.string.filter_category)).assertIsDisplayed()
        rule.onNodeWithTag("extensions").assertIsDisplayed()
    }

    @Test
    fun expansionFilter_includesExpansionsOutsideLoadedBrowsingPages() {
        val repository = object : CatalogueRepository by MockCatalogueRepository() {
            override suspend fun extensions(page: Int) =
                CatalogueResponse.Success(CataloguePage(MockExtensions.take(1), 2))
        }
        val browser = CatalogueViewModel(repository)
        setContent(browser)
        awaitText("151")
        assertTrue(browser.extensions.items.none { it.id == "promos" })
        awaitText(text(R.string.filter_extension))
        rule.onNodeWithContentDescription(text(R.string.filter_extension)).performClick()
        awaitText("Promos")
        rule.onNodeWithText("Promos").performClick()
        awaitText("Eevee")
        rule.onNodeWithText("Promos · ${text(R.string.data_unavailable)}").assertIsDisplayed()
    }

    @Test
    fun expansionOptionsFailure_canBeRetriedWithoutRetryingTheBrowser() {
        setContent()
        selectScenario(MockScenario.Offline)
        awaitText(text(R.string.search_extensions_retry))
        rule.onNodeWithText(text(R.string.search_extensions_retry)).performClick()
        awaitText(text(R.string.filter_extension))
        rule.onNodeWithContentDescription(text(R.string.filter_extension)).performClick()
        awaitText("Promos")
        rule.onNodeWithText("Promos").performClick()
        awaitText(text(R.string.catalogue_retry))
        rule.onNodeWithText(text(R.string.catalogue_retry)).performClick()
        awaitText("Eevee")
    }

    @Test
    fun noMatchAndOffline_areDistinctAndRecoverable() {
        setContent()
        awaitText("151")
        input(R.string.search_hint_name).performTextInput("zzz")
        awaitText(text(R.string.search_empty))
        selectScenario(MockScenario.Offline)
        awaitText(text(R.string.catalogue_offline))
        rule.onNodeWithText(text(R.string.catalogue_retry)).performClick()
        awaitText("151")
        input(R.string.search_hint_name).performTextInput("eevee")
        awaitText(text(R.string.catalogue_offline))
        rule.onNodeWithTag("search-results").assertIsDisplayed()
        rule.onNodeWithText(text(R.string.catalogue_retry)).performClick()
        awaitText("151 · 133/165")
    }

    @Test
    @Config(qualifiers = "fr")
    fun french_showsSearchTypesAndEnglishCardNames() {
        setContent()
        awaitText("151")
        rule.onNodeWithText("N° de collection").performClick()
        rule.onNodeWithContentDescription("Numéro de collection (ex. 133/165)")
            .performTextInput("60")
        awaitText("Umbreon")
        rule.onNodeWithText("Réinitialiser la recherche").assertIsDisplayed()
    }

    private fun showPromo() {
        val promo = "Promos · ${text(R.string.data_unavailable)}"
        rule.onNodeWithTag("search-results").performScrollToNode(hasText(promo))
        rule.onNodeWithText(promo).assertIsDisplayed()
    }

    private fun input(hint: Int) = rule.onNodeWithContentDescription(text(hint))

    private fun selectScenario(scenario: MockScenario) {
        rule.onNodeWithContentDescription(
            text(R.string.mock_label) + ": " + text(MockScenario.Success.labelRes)
        ).performClick()
        rule.onNodeWithText(text(scenario.labelRes)).performClick()
    }

    private fun text(resource: Int): String = context.getString(resource)

    private fun artwork(name: String) = context.getString(R.string.catalogue_mock_artwork, name)

    private fun awaitText(text: String, description: Boolean = false) {
        rule.waitUntil(timeoutMillis = 10_000) {
            val nodes = if (description) {
                rule.onAllNodesWithContentDescription(text)
            } else {
                rule.onAllNodesWithText(text)
            }
            nodes.fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun setContent(model: CatalogueViewModel = catalogue) {
        rule.setContent {
            PokeLedgerTheme {
                CatalogueScreen(model = model, search = search)
            }
        }
    }
}
