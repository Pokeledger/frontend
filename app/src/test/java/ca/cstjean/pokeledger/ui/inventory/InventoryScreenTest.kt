package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.common.FilterTags
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language. A tall screen, so
// that the end of the grid is composed.
@Config(qualifiers = "en-w411dp-h1600dp")
class InventoryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val holo = Possession("p1", card(), Finish.HOLO, 1)
    private val normal = Possession("p2", card(), Finish.NORMAL, 1)
    private val mine =
        Possession("p3", card("mine", "Pikachu des Alpes", isLocal = true), Finish.NORMAL, 12_000)

    private fun show(
        state: InventoryUiState,
        actions: InventoryActions = InventoryActions(),
        dark: Boolean = false
    ) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) { InventoryScreen(state = state, actions = actions) }
        }
    }

    @Test
    fun loading_isAnnounced() {
        show(InventoryUiState(isLoading = true))

        composeRule.onNodeWithText("Collection").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithText("Chargement de l'inventaire…").assertIsDisplayed()
    }

    @Test
    fun empty_invitesToAddACard() {
        var added = 0
        show(InventoryUiState(isLoading = false), InventoryActions(onAdd = { added++ }))

        composeRule.onNodeWithTag(InventoryTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Votre inventaire est vide").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.ADD).performClick()
        assertEquals(1, added)
    }

    @Test
    fun noMatch_isNotTheEmptyInventory_andClearsTheFilters() {
        var cleared = 0
        show(
            InventoryUiState(isLoading = false, filter = InventoryFilter(finish = Finish.HOLO)),
            InventoryActions(onClearFilters = { cleared++ })
        )

        composeRule.onNodeWithTag(InventoryTags.NO_MATCH).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.CLEAR_FILTERS).performClick()
        assertEquals(1, cleared)
    }

    @Test
    fun anError_isNotTheEmptyState_andCanBeRetried() {
        var retries = 0
        show(
            InventoryUiState(isLoading = false, failure = RequestFailure.NETWORK),
            InventoryActions(onRetry = { retries++ })
        )

        composeRule.onNodeWithTag(InventoryTags.ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.RETRY).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun aCard_isOneTile_withEveryFinish_andOpensItsDetail() {
        var opened: OwnedCard? = null
        show(
            InventoryUiState(isLoading = false, items = listOf(holo, normal, mine)),
            InventoryActions(onOpenCard = { opened = it })
        )

        composeRule.onNodeWithText("2 (Normale ×1, Holo ×1)").assertIsDisplayed()
        composeRule.onNodeWithText("Carte personnelle").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.card("eevee")).performClick()
        assertEquals(2, opened?.total)
    }

    @Test
    fun theSearchAndTheFilters_reachTheirActions() {
        val names = mutableListOf<String>()
        var set: String? = null
        var rarity: String? = null
        var finish: Finish? = null
        show(
            InventoryUiState(isLoading = false, sets = listOf(CardSet("sv3pt5", "151"))),
            InventoryActions(
                onNameChange = { names += it },
                onSetChange = { set = it },
                onRarityChange = { rarity = it },
                onFinishChange = { finish = it }
            )
        )

        composeRule.onNodeWithTag(InventoryTags.SEARCH).performTextInput("eev")
        composeRule.onNodeWithTag(FilterTags.SET).performClick()
        composeRule.onNodeWithTag("${FilterTags.SET}_sv3pt5").performClick()
        composeRule.onNodeWithTag(FilterTags.RARITY).performClick()
        composeRule.onNodeWithTag("${FilterTags.RARITY}_Rare").performClick()
        composeRule.onNodeWithTag(FilterTags.FINISH).performClick()
        composeRule.onNodeWithTag("${FilterTags.FINISH}_HOLO").performClick()

        assertEquals(listOf("eev"), names)
        assertEquals("sv3pt5", set)
        assertEquals("Rare", rarity)
        assertEquals(Finish.HOLO, finish)
    }

    @Test
    fun aChosenFilter_showsItsValue_andCanBeCleared() {
        var set: String? = "sv3pt5"
        show(
            InventoryUiState(
                isLoading = false,
                filter = InventoryFilter(setId = "sv3pt5"),
                sets = listOf(CardSet("sv3pt5", "151"))
            ),
            InventoryActions(onSetChange = { set = it })
        )

        composeRule.onNodeWithText("151").assertIsDisplayed()
        composeRule.onNodeWithTag(FilterTags.SET).performClick()
        composeRule.onNodeWithTag("${FilterTags.SET}_all").performClick()
        assertEquals(null, set)
    }

    @Test
    fun moreAndAFailureOfTheNextPage_areShownUnderTheGrid() {
        var more = 0
        show(
            InventoryUiState(
                isLoading = false,
                items = listOf(holo),
                hasMore = true,
                failure = RequestFailure.SERVER
            ),
            InventoryActions(onLoadMore = { more++ })
        )

        composeRule.onNodeWithText("Une erreur est survenue sur le serveur. Réessayez plus tard.")
            .assertExists()
        composeRule.onNodeWithTag(InventoryTags.MORE).performClick()
        assertEquals(1, more)
    }

    @Test
    fun theTabs_switchBetweenTheInventoryAndTheBinders_inTheDarkTheme() {
        var section by mutableStateOf(CollectionSection.INVENTORY)
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = true) {
                InventoryScreen(
                    state = InventoryUiState(
                        isLoading = false,
                        items = listOf(holo),
                        section = section
                    ),
                    actions = InventoryActions(onSelectSection = { section = it }),
                    bindersContent = { Text("binders here", Modifier.testTag("binders_slot")) }
                )
            }
        }

        composeRule.onNodeWithTag(InventoryTags.ADD).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.TAB_BINDERS).performClick()
        composeRule.onNodeWithTag("binders_slot").assertIsDisplayed()
        // « + Ajouter » adds a card to the inventory: it is not offered on the Classeur tab.
        composeRule.onNodeWithTag(InventoryTags.ADD).assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.TAB_INVENTORY).performClick()
        composeRule.onNodeWithTag(InventoryTags.card("eevee")).assertIsDisplayed()
    }

    private val prismatic = card(
        "leafeon",
        "Leafeon"
    ).copy(setId = "sv8pt5", setName = "Prismatic Evolutions")
    private val eevee = card().copy(setId = "sv3pt5")
    private val personal = card("mine", "Pikachu des Alpes", isLocal = true)

    @Test
    fun byDefault_theCardsAreUnderTheNameOfTheirExtension() {
        show(
            InventoryUiState(
                isLoading = false,
                items = listOf(
                    Possession("a", eevee, Finish.HOLO, 1),
                    Possession("b", prismatic, Finish.NORMAL, 2),
                    Possession("c", personal, Finish.NORMAL, 1)
                )
            )
        )

        composeRule.onNodeWithTag(InventoryTags.VIEW_SET).assertIsSelected()
        composeRule.onNodeWithTag(InventoryTags.header("sv3pt5")).assertIsDisplayed()
        composeRule.onNodeWithText("151").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.header("sv8pt5")).assertIsDisplayed()
        composeRule.onNodeWithText("Prismatic Evolutions").assertIsDisplayed()
        composeRule.onNodeWithTag(
            InventoryTags.header(InventoryUiState.PERSONAL)
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Cartes personnelles").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.card("eevee")).assertIsDisplayed()
        // The sorts of the « Par carte » view are not offered here.
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.NAME)).assertDoesNotExist()
    }

    @Test
    fun theCardView_hasNoExtensionHeaders_andOffersTheSorts() {
        show(
            InventoryUiState(
                isLoading = false,
                items = listOf(Possession("a", eevee, Finish.HOLO, 1)),
                filter = InventoryFilter(sort = InventorySort.RARITY)
            )
        )

        composeRule.onNodeWithTag(InventoryTags.VIEW_CARD).assertIsSelected()
        composeRule.onNodeWithTag(InventoryTags.header("sv3pt5")).assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.card("eevee")).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.RARITY)).assertIsSelected()
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.NAME)).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.QUANTITY)).assertIsDisplayed()
    }

    @Test
    fun theViewAndTheSortChips_reachTheirActions() {
        val views = mutableListOf<Boolean>()
        val sorts = mutableListOf<InventorySort>()
        show(
            InventoryUiState(
                isLoading = false,
                items = listOf(Possession("a", eevee, Finish.HOLO, 1)),
                filter = InventoryFilter(sort = InventorySort.NAME)
            ),
            InventoryActions(onViewChange = { views += it }, onSortChange = { sorts += it })
        )

        composeRule.onNodeWithTag(InventoryTags.VIEW_SET).performClick()
        composeRule.onNodeWithTag(InventoryTags.VIEW_CARD).performClick()
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.QUANTITY)).performClick()
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.RARITY)).performClick()

        assertEquals(listOf(false, true), views)
        assertEquals(listOf(InventorySort.QUANTITY, InventorySort.RARITY), sorts)
    }
}
