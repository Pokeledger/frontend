package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SearchInputError
import ca.cstjean.pokeledger.domain.catalog.SharedSets
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.CollectionSummary
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityFilter
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.common.FilterTags
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        Possession(
            "p3",
            card("mine", "Pikachu des Alpes", isLocal = true),
            Finish.NORMAL,
            12_000,
            11_999
        )
    private val jolteonHolo =
        Possession("p4", card("jolteon", "Jolteon"), Finish.HOLO, 3, duplicates = 2)
    private val jolteonReverse =
        Possession("p5", card("jolteon", "Jolteon"), Finish.REVERSE, 2, duplicates = 1)
    private val inventoryTags = CollectionControlTags(InventoryTags.INVENTORY)
    private val duplicateTags = CollectionControlTags(InventoryTags.DUPLICATES)

    private fun show(
        inventory: InventoryUiState = InventoryUiState(isLoading = false),
        actions: InventoryActions = InventoryActions(),
        duplicates: InventoryUiState = InventoryUiState(isLoading = false),
        dark: Boolean = false,
        start: CollectionTab = CollectionTab.INVENTORY
    ) {
        composeRule.setContent {
            var tab by remember { mutableStateOf(start) }
            PokeLedgerTheme(darkTheme = dark) {
                InventoryScreen(
                    tab = tab,
                    inventory = inventory,
                    duplicates = duplicates,
                    actions = actions.copy(
                        onSelectTab = {
                            tab = it
                            actions.onSelectTab(it)
                        }
                    ),
                    bindersContent = { Text("binders here", Modifier.testTag("binders_slot")) }
                )
            }
        }
    }

    private fun showDuplicates(
        state: InventoryUiState,
        actions: CollectionListActions = CollectionListActions()
    ) = show(
        duplicates = state,
        actions = InventoryActions(duplicates = actions),
        start = CollectionTab.DUPLICATES
    )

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
        show(actions = InventoryActions(onAdd = { added++ }))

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
            InventoryActions(inventory = CollectionListActions(onClearFilters = { cleared++ }))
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
            InventoryActions(inventory = CollectionListActions(onRetry = { retries++ }))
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
            InventoryActions(inventory = CollectionListActions(onOpenCard = { opened = it }))
        )

        composeRule.onNodeWithText("2 (Normale ×1, Holo ×1)").assertIsDisplayed()
        composeRule.onNodeWithText("Carte personnelle").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.card("eevee")).performClick()
        assertEquals(2, opened?.total)
    }

    @Test
    fun anInventoryTile_showsWhatIsOwned_andLeavesTheDoublesToTheDuplicatesTab() {
        show(InventoryUiState(isLoading = false, items = listOf(holo, normal, jolteonHolo, mine)))

        composeRule.onNodeWithTag(InventoryTags.card("jolteon")).assertIsDisplayed()
        composeRule.onNodeWithText("2 doubles").assertDoesNotExist()
        composeRule.onNodeWithText("11999 doubles").assertDoesNotExist()
    }

    @Test
    fun theSearchAndTheFilters_reachTheirActions() {
        val texts = mutableListOf<String>()
        var rarity: String? = null
        var finish: Finish? = null
        var field: SearchField? = null
        show(
            InventoryUiState(isLoading = false),
            InventoryActions(
                inventory = CollectionListActions(
                    onTextChange = { texts += it },
                    onFieldChange = { field = it },
                    onRarityChange = { rarity = it },
                    onFinishChange = { finish = it }
                )
            )
        )

        composeRule.onNodeWithTag(InventoryTags.SEARCH).performTextInput("eev")
        composeRule.onNodeWithTag(inventoryTags.field).performClick()
        composeRule.onNodeWithTag("${inventoryTags.field}_POKEDEX_NUMBER").performClick()
        // The extension is the « Par extension » view: the Inventaire tab has no Extension filter.
        composeRule.onNodeWithTag(FilterTags.SET).assertDoesNotExist()
        composeRule.onNodeWithTag(FilterTags.RARITY).performClick()
        composeRule.onNodeWithTag("${FilterTags.RARITY}_Rare").performClick()
        composeRule.onNodeWithTag(FilterTags.FINISH).performClick()
        composeRule.onNodeWithTag("${FilterTags.FINISH}_HOLO").performClick()

        assertEquals(listOf("eev"), texts)
        assertEquals(SearchField.POKEDEX_NUMBER, field)
        assertEquals("Rare", rarity)
        assertEquals(Finish.HOLO, finish)
    }

    @Test
    fun theInventoryHasNoCollectorNumberSearch() {
        show()

        composeRule.onNodeWithTag(inventoryTags.field).performClick()
        composeRule.onNodeWithTag("${inventoryTags.field}_NAME").assertExists()
        composeRule.onNodeWithTag("${inventoryTags.field}_COLLECTOR_NUMBER").assertDoesNotExist()
    }

    @Test
    fun anInvalidPokedexNumber_isExplainedUnderTheField_andNothingElseIsShown() {
        show(
            InventoryUiState(
                isLoading = false,
                filter = InventoryFilter(text = "2000", field = SearchField.POKEDEX_NUMBER),
                inputError = SearchInputError.INVALID_POKEDEX_NUMBER
            )
        )

        composeRule.onNodeWithText("Entrez un numéro de Pokédex de 1 à 1025.").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.EMPTY).assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.NO_MATCH).assertDoesNotExist()
    }

    @Test
    fun theDuplicatesSort_offersNameAndSetThenNumber() {
        var sort: InventorySort? = null
        // The Doubles tab keeps this chip; the Inventaire tab has « Par extension | Par carte » and its sorts.
        showDuplicates(
            InventoryUiState(isLoading = false),
            CollectionListActions(onSortChange = { sort = it })
        )

        composeRule.onNodeWithText("Tri : Nom (A → Z)").assertIsDisplayed()
        composeRule.onNodeWithTag(duplicateTags.sort).performClick()
        composeRule.onNodeWithText("Extension, puis numéro").assertIsDisplayed()
        composeRule.onNodeWithTag(duplicateTags.sortOption(InventorySort.SET)).performClick()
        assertEquals(InventorySort.SET, sort)
    }

    // The form is tested on its own: under Robolectric, a dialog window with a text field never gets idle.
    private fun showForm(current: QuantityFilter?, chosen: MutableList<QuantityFilter?>) {
        composeRule.setContent {
            PokeLedgerTheme { QuantityForm(current = current, onApply = { chosen += it }) }
        }
    }

    @Test
    fun theQuantityForm_refusesAnInvalidNumber_thenAppliesAtLeast() {
        val chosen = mutableListOf<QuantityFilter?>()
        showForm(null, chosen)

        composeRule.onNodeWithText(
            "Exemplaires d'une même carte dans une même finition."
        ).assertIsDisplayed()
        // Without a filter, the first choice is selected.
        composeRule.onNodeWithTag(QuantityDialogTags.EXACTLY).assertIsSelected()
        composeRule.onNodeWithTag(QuantityDialogTags.AT_LEAST).performClick()
        composeRule.onNodeWithTag(QuantityDialogTags.VALUE).performTextInput("0")
        composeRule.onNodeWithTag(QuantityDialogTags.APPLY).performClick()
        composeRule.onNodeWithText("La quantité doit être d'au moins 1.").assertIsDisplayed()
        composeRule.onNodeWithTag(QuantityDialogTags.VALUE).performTextReplacement("1.5")
        composeRule.onNodeWithText("La quantité doit être d'au moins 1.").assertDoesNotExist()
        composeRule.onNodeWithTag(QuantityDialogTags.APPLY).performClick()
        composeRule.onNodeWithText("La quantité doit être un nombre entier, sans décimale.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag(QuantityDialogTags.VALUE).performTextReplacement("")
        composeRule.onNodeWithTag(QuantityDialogTags.APPLY).performClick()
        composeRule.onNodeWithText("Entrez une quantité.").assertIsDisplayed()
        composeRule.onNodeWithTag(QuantityDialogTags.VALUE).performTextReplacement("99999999999")
        composeRule.onNodeWithTag(QuantityDialogTags.APPLY).performClick()
        composeRule.onNodeWithText("Cette quantité est trop grande.").assertIsDisplayed()
        assertTrue(chosen.isEmpty())

        composeRule.onNodeWithTag(QuantityDialogTags.VALUE).performTextReplacement("2")
        composeRule.onNodeWithTag(QuantityDialogTags.APPLY).performClick()

        assertEquals(listOf<QuantityFilter?>(QuantityFilter.AtLeast(2)), chosen)
    }

    @Test
    fun theQuantityForm_startsFromTheCurrentFilter_andAppliesExactly() {
        val chosen = mutableListOf<QuantityFilter?>()
        showForm(QuantityFilter.AtLeast(5), chosen)

        composeRule.onNodeWithText("5").assertIsDisplayed()
        composeRule.onNodeWithTag(QuantityDialogTags.EXACTLY).performClick()
        composeRule.onNodeWithTag(QuantityDialogTags.VALUE).performTextReplacement("1")
        composeRule.onNodeWithTag(QuantityDialogTags.APPLY).performClick()
        composeRule.onNodeWithTag(QuantityDialogTags.AT_LEAST).performClick()
        composeRule.onNodeWithTag(QuantityDialogTags.APPLY).performClick()

        assertEquals(listOf(QuantityFilter.Exactly(1), QuantityFilter.AtLeast(1)), chosen)
    }

    @Test
    fun theQuantityForm_keepsAnExactFilter_andClearRemovesIt() {
        val chosen = mutableListOf<QuantityFilter?>()
        showForm(QuantityFilter.Exactly(3), chosen)

        composeRule.onNodeWithTag(QuantityDialogTags.APPLY).performClick()
        composeRule.onNodeWithTag(QuantityDialogTags.CLEAR).performClick()

        assertEquals(listOf(QuantityFilter.Exactly(3), null), chosen)
    }

    @Test
    fun theQuantityChip_showsTheFilter() {
        show(
            InventoryUiState(
                isLoading = false,
                filter = InventoryFilter(quantity = QuantityFilter.AtLeast(5))
            )
        )

        composeRule.onNodeWithText("Quantité ≥ 5").assertIsDisplayed()
    }

    @Test
    fun anExactQuantity_isShownOnTheChip() {
        show(
            InventoryUiState(
                isLoading = false,
                filter = InventoryFilter(quantity = QuantityFilter.Exactly(1))
            )
        )

        composeRule.onNodeWithText("Quantité = 1").assertIsDisplayed()
    }

    @Test
    fun aChosenFilter_showsItsValue_andCanBeCleared() {
        var set: String? = "sv3pt5"
        showDuplicates(
            InventoryUiState(
                isLoading = false,
                filter = InventoryFilter(setId = "sv3pt5"),
                sets = listOf(CardSet("sv3pt5", "151"))
            ),
            CollectionListActions(onSetChange = { set = it })
        )

        composeRule.onNodeWithText("151").assertIsDisplayed()
        composeRule.onNodeWithTag(FilterTags.SET).performClick()
        composeRule.onNodeWithTag("${FilterTags.SET}_all").performClick()
        assertEquals(null, set)
    }

    @Test
    fun moreAndAFailureWithCards_areShownWithTheCardsKept() {
        var more = 0
        show(
            InventoryUiState(
                isLoading = false,
                items = listOf(holo),
                hasMore = true,
                failure = RequestFailure.SERVER
            ),
            InventoryActions(inventory = CollectionListActions(onLoadMore = { more++ }))
        )

        composeRule.onNodeWithText("Une erreur est survenue sur le serveur. Réessayez plus tard.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.card("eevee")).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.MORE).performClick()
        assertEquals(1, more)
    }

    @Test
    fun pullingDown_refreshesTheList_evenWhenItIsEmpty() {
        var pulls = 0
        show(
            actions = InventoryActions(
                inventory = CollectionListActions(onPullToRefresh = {
                    pulls++
                })
            )
        )

        composeRule.onNodeWithTag(InventoryTags.of(InventoryTags.INVENTORY, "refresh"))
            .performTouchInput { swipeDown() }
        composeRule.waitForIdle()

        assertEquals(1, pulls)
    }

    @Test
    fun theTabs_reportTheirChoice_andTheBinderTabShowsTheBinders_inTheDarkTheme() {
        val tabs = mutableListOf<CollectionTab>()
        show(
            InventoryUiState(isLoading = false, items = listOf(holo)),
            InventoryActions(onSelectTab = { tabs += it }),
            dark = true
        )

        composeRule.onNodeWithTag(InventoryTags.TAB_BINDERS).performClick()
        composeRule.onNodeWithTag("binders_slot").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.TAB_DUPLICATES).performClick()
        composeRule.onNodeWithText("Aucun double").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.TAB_INVENTORY).performClick()
        composeRule.onNodeWithTag(InventoryTags.card("eevee")).assertIsDisplayed()
        assertEquals(
            listOf(CollectionTab.BINDERS, CollectionTab.DUPLICATES, CollectionTab.INVENTORY),
            tabs
        )
    }

    @Test
    fun theDuplicates_showTheExtraCopiesPerFinish_andTheirSummary() {
        var opened: OwnedCard? = null
        showDuplicates(
            InventoryUiState(
                isLoading = false,
                items = listOf(jolteonHolo, jolteonReverse),
                summary = CollectionSummary(copies = 5, distinctCards = 1, duplicates = 3)
            ),
            CollectionListActions(onOpenCard = { opened = it })
        )

        composeRule.onNodeWithText("3 doubles · sur 1 carte").assertIsDisplayed()
        composeRule.onNodeWithText("+2 Holo · +1 Reverse").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.duplicateCard("jolteon")).performClick()
        assertEquals(3, opened?.duplicates)
    }

    @Test
    fun theDuplicateSummary_isPluralOverSeveralCards() {
        showDuplicates(
            InventoryUiState(
                isLoading = false,
                items = listOf(jolteonHolo),
                summary = CollectionSummary(copies = 412, distinctCards = 25, duplicates = 38)
            )
        )

        composeRule.onNodeWithText("38 doubles · sur 25 cartes").assertIsDisplayed()
    }

    @Test
    fun theDuplicates_haveNoQuantityFilter_butTheirOwnSearchAndSort() {
        var sort: InventorySort? = null
        showDuplicates(
            InventoryUiState(isLoading = false),
            CollectionListActions(onSortChange = {
                sort =
                    it
            })
        )

        composeRule.onNodeWithTag(duplicateTags.quantity).assertDoesNotExist()
        composeRule.onNodeWithTag(duplicateTags.search).assertIsDisplayed()
        composeRule.onNodeWithTag(duplicateTags.sort).performClick()
        composeRule.onNodeWithTag(duplicateTags.sortOption(InventorySort.SET)).performClick()
        assertEquals(InventorySort.SET, sort)
    }

    @Test
    fun noDuplicates_isItsOwnEmptyState_andExplainsTheRule() {
        showDuplicates(InventoryUiState(isLoading = false))

        composeRule.onNodeWithTag(
            InventoryTags.of(InventoryTags.DUPLICATES, "empty")
        ).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Aucune carte n'est en plus d'un exemplaire dans la même finition. " +
                "Une normale et une holo de la même carte ne font pas un double."
        ).assertIsDisplayed()
    }

    @Test
    fun duplicatesLoadingNoMatchAndError_areDistinct() {
        var retries = 0
        showDuplicates(
            InventoryUiState(isLoading = false, failure = RequestFailure.NETWORK),
            CollectionListActions(onRetry = { retries++ })
        )
        composeRule.onNodeWithTag(
            InventoryTags.of(InventoryTags.DUPLICATES, "retry")
        ).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun duplicatesLoading_isAnnounced() {
        showDuplicates(InventoryUiState(isLoading = true))

        composeRule.onNodeWithText("Chargement des doubles…").assertIsDisplayed()
    }

    @Test
    fun duplicatesNoMatch_saysSo() {
        showDuplicates(InventoryUiState(isLoading = false, filter = InventoryFilter(setId = "sv1")))

        composeRule.onNodeWithText("Aucun double ne correspond à ces filtres.").assertIsDisplayed()
    }

    @Test
    fun anUnavailableSummary_doesNotHideTheDuplicates() {
        showDuplicates(
            InventoryUiState(isLoading = false, items = listOf(jolteonHolo), summaryFailed = true)
        )

        composeRule.onNodeWithTag(InventoryTags.SUMMARY_FAILED).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.duplicateCard("jolteon")).assertIsDisplayed()
    }

    @Test
    fun theGrid_startsFromTheSavedPosition_andSavesItWhenItLeaves() {
        val many = (1..120).map {
            Possession("p$it", card("c$it", "Card %03d".format(it)), Finish.NORMAL, 1)
        }
        val saved = mutableListOf<Triple<Int, Int, Int>>()
        var shown by mutableStateOf(true)
        composeRule.setContent {
            PokeLedgerTheme {
                if (shown) {
                    InventoryScreen(
                        tab = CollectionTab.INVENTORY,
                        inventory = InventoryUiState(
                            isLoading = false,
                            items = many,
                            listId = 4,
                            scroll = GridScroll(4, 45, 0)
                        ),
                        duplicates = InventoryUiState(isLoading = false),
                        actions = InventoryActions(
                            inventory = CollectionListActions(
                                onSaveScroll = { id, index, offset ->
                                    saved +=
                                        Triple(id, index, offset)
                                }
                            )
                        )
                    )
                }
            }
        }

        composeRule.onNodeWithTag(InventoryTags.card("c1")).assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.card("c46")).assertIsDisplayed()
        composeRule.runOnUiThread { shown = false }
        composeRule.waitForIdle()

        assertEquals(listOf(Triple(4, 45, 0)), saved)
    }

    @Test
    fun comingBackFromACard_keepsTheTab_andReadsTheListOnlyAfterAChange() {
        val repository = FakeInventoryRepository().apply {
            listResult = InventoryResult.Success(PagedResult(listOf(jolteonHolo), 1, 1))
        }
        val changes = InventoryChanges()
        val sets = SharedSets(FakeCatalogRepository())
        val inventory = InventoryViewModel(repository, sets, changes)
        val duplicates = DuplicatesViewModel(repository, sets, changes)
        // The cards one by one (the extension view has its own tests).
        inventory.onViewChange(byCard = true)
        var cardOpen by mutableStateOf(false)
        var tab by mutableStateOf(CollectionTab.INVENTORY)
        composeRule.setContent {
            PokeLedgerTheme {
                // As PrivateNavigation: an open card replaces the Collection, the tab is kept outside.
                if (!cardOpen) {
                    InventoryRoute(
                        inventory = inventory,
                        duplicates = duplicates,
                        selected = tab,
                        onSelectTab = { tab = it },
                        onAdd = {},
                        onOpenCard = { cardOpen = true },
                        onOpenSet = {},
                        bindersContent = {}
                    )
                }
            }
        }
        // Inventaire, then Doubles: one first read each.
        composeRule.onNodeWithTag(InventoryTags.TAB_DUPLICATES).performClick()
        composeRule.waitForIdle()
        assertEquals(2, repository.listCalls.size)

        composeRule.onNodeWithTag(InventoryTags.duplicateCard("jolteon")).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(InventoryTags.duplicateCard("jolteon")).assertDoesNotExist()
        composeRule.runOnUiThread { cardOpen = false }
        composeRule.waitForIdle()
        assertEquals(CollectionTab.DUPLICATES, tab)
        assertEquals(2, repository.listCalls.size)

        // A change made in the card: the list is read again on the way back.
        composeRule.onNodeWithTag(InventoryTags.duplicateCard("jolteon")).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(InventoryTags.duplicateCard("jolteon")).assertDoesNotExist()
        changes.changed()
        composeRule.runOnUiThread { cardOpen = false }
        composeRule.waitForIdle()
        assertEquals(3, repository.listCalls.size)
        composeRule.onNodeWithTag(InventoryTags.duplicateCard("jolteon")).assertIsDisplayed()
    }
}
