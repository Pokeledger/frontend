package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.PokemonSpecies
import ca.cstjean.pokeledger.domain.catalog.SetSort
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.ui.TestBack
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.common.CardImageTags
import ca.cstjean.pokeledger.ui.common.FilterTags
import ca.cstjean.pokeledger.ui.common.FinishTags
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The catalogue opens on its extensions; the cards show their finishes, without fake pictures. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class CatalogueSetsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val back = TestBack()

    private val sets =
        listOf(CardSet("sv3pt5", "151"), CardSet("old", "Old Set", supported = false))

    private fun show(state: CatalogueUiState, actions: CatalogueActions = CatalogueActions()) {
        composeRule.setContent {
            PokeLedgerTheme { back.Provide { CatalogueScreen(state, actions) } }
        }
    }

    @Test
    fun aFailedSortKeepsTheExtensionsAndOffersRetryForTheChosenOrder() {
        var fail = false
        val calls = mutableListOf<SetSort>()
        val repository = object : CatalogRepository by FakeCatalogRepository() {
            override suspend fun sets(sort: SetSort): SetsResult {
                calls += sort
                return if (fail) {
                    SetsResult.Failed(RequestFailure.NETWORK)
                } else {
                    SetsResult.Success(if (sort == SetSort.NAME) sets.reversed() else sets)
                }
            }
        }
        val vm = CatalogueViewModel(repository, SavedStateHandle())
        composeRule.setContent { PokeLedgerTheme { CatalogueRoute(vm, {}) } }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            fail = true
            vm.onSetSortChange(SetSort.NAME)
        }
        composeRule.waitForIdle()
        assertEquals(sets, vm.state.value.sets)
        composeRule.onNodeWithTag(CatalogueTags.SETS_ERROR).assertExists()
        composeRule.runOnIdle { fail = false }
        composeRule.onNodeWithTag(CatalogueTags.SETS_RETRY).performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(SetSort.RECENT, SetSort.NAME, SetSort.NAME), calls)
        assertEquals(sets.reversed(), vm.state.value.sets)
        composeRule.onNodeWithTag(CatalogueTags.SETS_ERROR).assertDoesNotExist()
    }

    @Test
    fun theEntry_listsTheExtensions_andOneOpensItsCards() {
        var opened: String? = null
        val texts = mutableListOf<String>()
        show(
            CatalogueUiState(isLoading = false, sets = sets),
            CatalogueActions(onOpenSet = { opened = it }, onTextChange = { texts += it })
        )

        composeRule.onNodeWithTag(CatalogueTags.SETS).assertIsDisplayed()
        composeRule.onNodeWithText("Extension non prise en charge").assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogueTags.set("old")).assertIsNotEnabled()
        // The button provides a searchable alternative to the initial list.
        composeRule.onNodeWithTag(FilterTags.SET).assertExists()
        composeRule.onNodeWithTag(CatalogueTags.set("sv3pt5")).performClick()
        assertEquals("sv3pt5", opened)
        // The search stays at hand.
        composeRule.onNodeWithTag(CatalogueTags.SEARCH).performTextInput("eev")
        assertEquals(listOf("eev"), texts)
    }

    @Test
    fun aPokemonNumber_isTypedWithoutScrollingAList() {
        var chosen: Int? = null
        show(
            CatalogueUiState(
                query = CardQuery(text = "a"),
                isLoading = false,
                pokemon = (1..400).map { PokemonSpecies(it, "Pokémon $it") }
            ),
            CatalogueActions(onPokemonChange = { chosen = it })
        )

        composeRule.onNodeWithTag(FilterTags.POKEMON).performClick()
        // Only the choices in view are composed, not the 400.
        composeRule.onAllNodesWithTag("${FilterTags.POKEMON}_400").assertCountEquals(0)
        composeRule.onNodeWithTag("${FilterTags.POKEMON}_input").performTextInput("2")
        composeRule.onNodeWithTag("${FilterTags.POKEMON}_apply").performClick()
        assertEquals(2, chosen)
    }

    @Test
    fun theSearchablePickerReplacesTheList_andBackOnlyClosesThePicker() {
        var reset = 0
        show(
            CatalogueUiState(query = CardQuery(text = "eev"), isLoading = false, sets = sets),
            CatalogueActions(onReset = { reset++ })
        )
        composeRule.onNodeWithTag(FilterTags.SET).performClick()
        composeRule.onNodeWithTag("${FilterTags.SET}_picker").assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogueTags.LIST).assertDoesNotExist()
        composeRule.onNodeWithTag("${FilterTags.SET}_search").performTextInput("151")
        composeRule.onNodeWithTag("${FilterTags.SET}_old").assertDoesNotExist()
        composeRule.onNodeWithTag("${FilterTags.SET}_clear_search").performClick()
        composeRule.onNodeWithTag("${FilterTags.SET}_old").assertExists()
        composeRule.runOnIdle { back.press() }
        composeRule.onNodeWithTag("${FilterTags.SET}_picker").assertDoesNotExist()
        composeRule.onNodeWithTag(CatalogueTags.LIST).assertExists()
        assertEquals(0, reset)
    }

    @Test
    fun anExtensionWhoseNameIsUnknown_isNeverShownByItsIdentifier() {
        show(
            CatalogueUiState(
                query = CardQuery(setId = "sv3pt5"),
                cards = listOf(card()),
                isLoading = false
            )
        )

        composeRule.onNodeWithTag(CatalogueTags.HEADER).assertTextEquals("Extension")
    }

    @Test
    fun theExtensions_haveTheirLoadingEmptyAndFailedStates() {
        var retried = 0
        var state by mutableStateOf(
            CatalogueUiState(isLoading = false, setsLoading = true)
        )
        composeRule.setContent {
            PokeLedgerTheme {
                CatalogueScreen(state, CatalogueActions(onRetrySets = { retried++ }))
            }
        }

        composeRule.onNodeWithTag(CatalogueTags.SETS_LOADING).assertIsDisplayed()
        state = CatalogueUiState(isLoading = false)
        composeRule.onNodeWithTag(CatalogueTags.SETS_EMPTY).assertIsDisplayed()
        state = CatalogueUiState(isLoading = false, setsFailure = RequestFailure.NETWORK)
        composeRule.onNodeWithTag(CatalogueTags.SETS_RETRY).performClick()
        assertEquals(1, retried)
    }

    @Test
    fun theCardsOfAnExtension_nameIt_andGoBackToTheExtensions() {
        var reset = 0
        show(
            CatalogueUiState(
                query = CardQuery(setId = "sv3pt5"),
                cards = listOf(card(finishes = listOf(Finish.NORMAL, Finish.HOLO))),
                isLoading = false,
                sets = sets
            ),
            CatalogueActions(onReset = { reset++ })
        )

        composeRule.onNodeWithTag(CatalogueTags.HEADER).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogueTags.HEADER).assertTextEquals("151")
        // The finishes of the card, each with its icon and name; no fake picture.
        composeRule.onNodeWithTag(FinishTags.badge(Finish.HOLO), useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("Holo", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodesWithTag(FinishTags.badge(Finish.REVERSE), useUnmergedTree = true)
            .assertCountEquals(0)
        composeRule.onNodeWithTag(CardImageTags.PLACEHOLDER, useUnmergedTree = true).assertExists()
        composeRule.runOnIdle { back.press() }
        assertEquals(1, reset)
    }

    @Test
    fun aSearchWithoutExtension_saysItCoversTheWholeCatalog_andThePokemonChipFilters() {
        var chosen: Int? = null
        var retried = 0
        show(
            CatalogueUiState(
                query = CardQuery(text = "eev"),
                cards = listOf(card()),
                isLoading = false,
                sets = sets,
                pokemon = listOf(PokemonSpecies(133, "Eevee")),
                pokemonFailure = RequestFailure.SERVER
            ),
            CatalogueActions(onPokemonChange = { chosen = it }, onRetryPokemon = { retried++ })
        )

        composeRule.onNodeWithText("Résultats dans tout le catalogue").assertIsDisplayed()
        composeRule.onNodeWithTag(FilterTags.POKEMON).performClick()
        composeRule.onNodeWithTag("${FilterTags.POKEMON}_input").performTextInput("133")
        composeRule.onNodeWithTag("${FilterTags.POKEMON}_apply").performClick()
        assertEquals(133, chosen)
        composeRule.onNodeWithTag(CatalogueTags.POKEMON_RETRY).performClick()
        assertEquals(1, retried)
    }
}
