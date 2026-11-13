package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SearchInputError
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.common.FilterTags
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "fr")
class CatalogueScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(state: CatalogueUiState, actions: CatalogueActions = CatalogueActions()) {
        composeRule.setContent { PokeLedgerTheme { CatalogueScreen(state, actions) } }
    }

    @Test
    fun theCards_areListedWithTheirExtensionAndNumber_andOpenTheirDetail() {
        var opened: CatalogCard? = null
        show(
            CatalogueUiState(
                query = CardQuery(setId = "sv3pt5"),
                cards = listOf(card(), card("mine", "Mine", isLocal = true)),
                isLoading = false
            ),
            CatalogueActions(onOpenCard = { opened = it })
        )

        composeRule.onNodeWithText("Catalogue").assertIsDisplayed()
        composeRule.onNodeWithText("151 · 133/165").assertIsDisplayed()
        composeRule.onNodeWithText("Hors extension · 133/165").assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogueTags.card("eevee")).performClick()
        assertEquals("eevee", opened?.id)
    }

    @Test
    fun theSearch_theFieldAndTheFilters_reachTheirActions() {
        val texts = mutableListOf<String>()
        var field: SearchField? = null
        var category: CardCategory? = null
        var set: String? = null
        show(
            CatalogueUiState(
                query = CardQuery(setId = "sv3pt5"),
                isLoading = false,
                sets = listOf(CardSet("sv3pt5", "151"), CardSet("x", "X", false))
            ),
            CatalogueActions(
                onTextChange = { texts += it },
                onFieldChange = { field = it },
                onCategoryChange = { category = it },
                onSetChange = { set = it }
            )
        )

        composeRule.onNodeWithTag(CatalogueTags.SEARCH).performTextInput("eev")
        composeRule.onNodeWithTag(CatalogueTags.FIELD).performClick()
        composeRule.onNodeWithTag("${CatalogueTags.FIELD}_POKEDEX_NUMBER").performClick()
        composeRule.onNodeWithTag(FilterTags.CATEGORY).performClick()
        composeRule.onNodeWithTag("${FilterTags.CATEGORY}_TRAINER").performClick()
        composeRule.onNodeWithTag(FilterTags.SET).performClick()
        composeRule.onNodeWithTag("${FilterTags.SET}_x").assertIsNotEnabled()
        composeRule.onNodeWithTag("${FilterTags.SET}_search").performTextInput("151")
        composeRule.onNodeWithTag("${FilterTags.SET}_sv3pt5").performClick()

        assertEquals("eev", texts.first())
        assertEquals(SearchField.POKEDEX_NUMBER, field)
        assertEquals(CardCategory.TRAINER, category)
        assertEquals("sv3pt5", set)
    }

    @Test
    fun noResult_offersToReset_andAnErrorToRetry() {
        var resets = 0
        show(
            CatalogueUiState(isLoading = false, query = CardQuery(text = "zzz")),
            CatalogueActions(onReset = { resets++ })
        )

        composeRule.onNodeWithTag(CatalogueTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogueTags.RESET).performClick()
        assertEquals(1, resets)
    }

    @Test
    fun aFailure_canBeRetried_andTheExtensionsToo() {
        var retries = 0
        var setRetries = 0
        show(
            CatalogueUiState(
                query = CardQuery(setId = "sv3pt5"),
                isLoading = false,
                failure = RequestFailure.NETWORK,
                setsFailure = RequestFailure.NETWORK
            ),
            CatalogueActions(onRetry = { retries++ }, onRetrySets = { setRetries++ })
        )

        composeRule.onNodeWithTag(CatalogueTags.RETRY).performClick()
        composeRule.onNodeWithTag(CatalogueTags.SETS_RETRY).performClick()
        assertEquals(1, retries)
        assertEquals(1, setRetries)
    }

    @Test
    fun anInvalidText_showsItsError_andLoadingIsAnnounced() {
        show(
            CatalogueUiState(
                isLoading = false,
                query = CardQuery(text = "x", field = SearchField.COLLECTOR_NUMBER),
                inputError = SearchInputError.INVALID_COLLECTOR_NUMBER
            )
        )

        composeRule.onNodeWithText(
            "Utilisez seulement des lettres, des chiffres, « / » et « - », 16 caractères au plus."
        ).assertIsDisplayed()
    }

    @Test
    fun loading_andMore_areShown() {
        var more = 0
        show(
            CatalogueUiState(
                query = CardQuery(setId = "sv3pt5"),
                cards = listOf(card()),
                isLoading = false,
                hasMore = true,
                failure = RequestFailure.SERVER
            ),
            CatalogueActions(onLoadMore = { more++ })
        )

        composeRule.onNodeWithTag(CatalogueTags.MORE).performScrollTo().performClick()
        assertEquals(1, more)
    }

    @Test
    fun theFirstPage_isAnnouncedWhileLoading() {
        show(CatalogueUiState(query = CardQuery(setId = "sv3pt5")))

        composeRule.onNodeWithTag(CatalogueTags.LOADING).assertIsDisplayed()
    }

    @Test
    fun everyErrorOfTheText_hasItsMessage() {
        show(CatalogueUiState(isLoading = false, inputError = SearchInputError.NAME_TOO_LONG))

        composeRule.onNodeWithText("Le nom compte au plus 100 caractères.").assertIsDisplayed()
    }

    @Test
    fun aPokedexError_hasItsMessage() {
        show(
            CatalogueUiState(
                isLoading = false,
                query = CardQuery(field = SearchField.POKEDEX_NUMBER),
                inputError = SearchInputError.INVALID_POKEDEX_NUMBER
            )
        )

        composeRule.onNodeWithText("Entrez un numéro de Pokédex de 1 à 1025.").assertIsDisplayed()
    }
}
