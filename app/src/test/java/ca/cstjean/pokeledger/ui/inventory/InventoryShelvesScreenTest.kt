package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.SetShelf
import ca.cstjean.pokeledger.domain.inventory.ShelfSort
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.common.FilterTags
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The Inventaire tab of the Collection: « Par extension » (a row per extension, the default) and « Par carte »,
 * the layout of its controls (search, view, filters, order), and the tabs. The lists themselves are in
 * [InventoryScreenTest].
 */
@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language. A tall screen.
@Config(qualifiers = "en-w411dp-h1600dp")
class InventoryShelvesScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val holo = Possession("p1", card(), Finish.HOLO, 1)
    private val tags = CollectionControlTags(InventoryTags.INVENTORY)

    // The Inventaire tab as the ViewModel starts it: « Par extension », unless [filter] says otherwise.
    @Suppress("LongParameterList")
    private fun ui(
        isLoading: Boolean = true,
        items: List<Possession> = emptyList(),
        shelves: List<SetShelf> = emptyList(),
        filter: InventoryFilter = InventoryFilter(sort = InventorySort.SET),
        hasMore: Boolean = false,
        failure: RequestFailure? = null,
        filtersOpen: Boolean = true
    ) = InventoryUiState(
        filtersOpen = filtersOpen,
        filter = filter,
        items = items,
        shelves = shelves,
        hasShelves = true,
        isLoading = isLoading,
        hasMore = hasMore,
        failure = failure
    )

    private fun show(
        state: InventoryUiState,
        actions: InventoryActions = InventoryActions(),
        dark: Boolean = false
    ) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) {
                InventoryScreen(
                    tab = CollectionTab.INVENTORY,
                    inventory = state,
                    duplicates = InventoryUiState(isLoading = false),
                    actions = actions
                )
            }
        }
    }

    @Test
    fun theTabs_switchBetweenTheInventoryTheDuplicatesAndTheBinders_inTheDarkTheme() {
        var tab by mutableStateOf(CollectionTab.INVENTORY)
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = true) {
                InventoryScreen(
                    tab = tab,
                    inventory = ui(
                        isLoading = false,
                        shelves = listOf(shelf("sv3pt5", "151", eevee, holo))
                    ),
                    duplicates = InventoryUiState(isLoading = false),
                    actions = InventoryActions(onSelectTab = { tab = it }),
                    bindersContent = { Text("binders here", Modifier.testTag("binders_slot")) }
                )
            }
        }

        composeRule.onNodeWithTag(InventoryTags.ADD).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.TAB_DUPLICATES).performClick()
        composeRule.onNodeWithTag(InventoryTags.ADD).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.TAB_BINDERS).performClick()
        composeRule.onNodeWithTag("binders_slot").assertIsDisplayed()
        // « + Ajouter » adds a card to the inventory: it is not offered on the Classeur tab.
        composeRule.onNodeWithTag(InventoryTags.ADD).assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.TAB_INVENTORY).performClick()
        composeRule.onNodeWithTag(InventoryTags.shelf("sv3pt5")).assertIsDisplayed()
    }

    private val prismatic = card(
        "leafeon",
        "Leafeon"
    ).copy(setId = "sv8pt5", setName = "Prismatic Evolutions")
    private val eevee = card().copy(setId = "sv3pt5")
    private val personal = card("mine", "Pikachu des Alpes", isLocal = true)

    @Test
    fun byDefault_everyExtensionIsOneRow_withItsNameAndHowManyCards() {
        show(
            ui(
                isLoading = false,
                shelves = listOf(
                    shelf(
                        "sv3pt5",
                        "151",
                        eevee,
                        Possession("a", eevee, Finish.HOLO, 1),
                        count = 7
                    ),
                    shelf(
                        "sv8pt5",
                        "Prismatic Evolutions",
                        eevee,
                        Possession("b", prismatic, Finish.NORMAL, 2),
                        count = 1
                    ),
                    shelf(
                        InventoryFilter.PERSONAL_SET,
                        null,
                        eevee,
                        Possession("c", personal, Finish.NORMAL, 1),
                        count = 1
                    )
                )
            )
        )

        composeRule.onNodeWithTag(InventoryTags.VIEW_SET).assertIsSelected()
        composeRule.onNodeWithTag(InventoryTags.header("sv3pt5")).assertIsDisplayed()
        composeRule.onNodeWithText("151").assertIsDisplayed()
        composeRule.onAllNodesWithText("7 cartes").onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.header("sv8pt5")).assertIsDisplayed()
        composeRule.onNodeWithText("Prismatic Evolutions").assertIsDisplayed()
        composeRule.onNodeWithTag(
            InventoryTags.header(InventoryFilter.PERSONAL_SET)
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Cartes personnelles").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.shelf("sv3pt5")).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.card("eevee")).assertExists()
        // The sorts of the « Par carte » view are not offered here.
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.NAME)).assertDoesNotExist()
    }

    @Test
    fun theCardView_hasNoExtensionHeaders_andOffersTheSorts() {
        show(
            ui(
                isLoading = false,
                items = listOf(Possession("a", eevee, Finish.HOLO, 1)),
                filter = InventoryFilter(sort = InventorySort.NAME)
            )
        )

        composeRule.onNodeWithTag(InventoryTags.VIEW_CARD).assertIsSelected()
        composeRule.onNodeWithTag(InventoryTags.header("sv3pt5")).assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.card("eevee")).assertIsDisplayed()
        // One « Ordre » menu (by name or by quantity), no « Trier par », no sort by rarity (Rareté is a filter).
        composeRule.onNodeWithText("Trier par").assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.RARITY)).assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.NAME)).assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).assertIsDisplayed()
    }

    @Test
    fun theViewAndTheSortChips_reachTheirActions() {
        val views = mutableListOf<Boolean>()
        val sorts = mutableListOf<InventorySort>()
        var toggles = 0
        show(
            ui(
                isLoading = false,
                items = listOf(Possession("a", eevee, Finish.HOLO, 1)),
                filter = InventoryFilter(sort = InventorySort.NAME)
            ),
            InventoryActions(
                inventory = CollectionListActions(
                    onViewChange = { views += it },
                    onSortChange = { sorts += it },
                    onToggleFilters = { toggles++ }
                )
            )
        )

        composeRule.onNodeWithTag(InventoryTags.VIEW_SET).performClick()
        composeRule.onNodeWithTag(InventoryTags.VIEW_CARD).performClick()
        composeRule.onNodeWithTag(InventoryTags.FILTERS).performClick()
        // « Nom (A → Z) » of the « Ordre » menu gives back the order by name.
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).performClick()
        composeRule.onNodeWithTag("${InventoryTags.QUANTITY_ORDER}_all").performClick()

        assertEquals(listOf(false, true), views)
        assertEquals(listOf(InventorySort.NAME), sorts)
        assertEquals(1, toggles)
    }

    // A row of an extension: [owned] cards, shown out of [count].
    private fun shelf(key: String, name: String?, vararg owned: Any, count: Int? = null): SetShelf {
        val possessions = owned.filterIsInstance<Possession>()
        val cards = OwnedCard.group(possessions)
        return SetShelf(key, name, count ?: cards.size, cards)
    }

    // Eight cards of one extension, to tell what is in view from what has to be slid into view.
    private fun cardsOf(setId: String, count: Int) = (1..count).map {
        Possession(
            "p$it",
            card("c$it", "Card $it").copy(setId = setId, setName = "151"),
            Finish.NORMAL,
            1
        )
    }

    @Test
    fun aRow_showsThreeCardsAtOnce_andSlidingShowsTheOthers() {
        val owned = cardsOf("sv3pt5", 8)
        show(
            ui(
                isLoading = false,
                shelves = listOf(SetShelf("sv3pt5", "151", 8, OwnedCard.group(owned)))
            )
        )

        // The row is a single line: its first three cards are in view, the sixth is not composed yet.
        composeRule.onNodeWithTag(InventoryTags.card("c1")).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.card("c3")).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.card("c8")).assertDoesNotExist()

        composeRule.onNodeWithTag(
            InventoryTags.shelf("sv3pt5")
        ).performScrollToNode(hasTestTag(InventoryTags.card("c8")))

        composeRule.onNodeWithTag(InventoryTags.card("c8")).assertIsDisplayed()
        // Sliding back to the left shows the first ones again.
        composeRule.onNodeWithTag(
            InventoryTags.shelf("sv3pt5")
        ).performScrollToNode(hasTestTag(InventoryTags.card("c1")))
        composeRule.onNodeWithTag(InventoryTags.card("c1")).assertIsDisplayed()
    }

    @Test
    fun pressingTheNameOfAnExtension_opensItsCards() {
        val opened = mutableListOf<String>()
        show(
            ui(
                isLoading = false,
                shelves = listOf(shelf("sv3pt5", "151", Possession("a", eevee, Finish.HOLO, 1)))
            ),
            InventoryActions(inventory = CollectionListActions(onOpenSet = { opened += it.key }))
        )

        composeRule.onNodeWithTag(InventoryTags.header("sv3pt5")).performClick()

        assertEquals(listOf("sv3pt5"), opened)
    }

    @Test
    fun aLongRow_endsWithASeeAllTile_thatOpensTheExtensionToo() {
        val opened = mutableListOf<String>()
        val owned = cardsOf("sv3pt5", 10)
        show(
            ui(
                isLoading = false,
                shelves = listOf(SetShelf("sv3pt5", "151", 25, OwnedCard.group(owned)))
            ),
            InventoryActions(inventory = CollectionListActions(onOpenSet = { opened += it.key }))
        )

        composeRule.onNodeWithTag(
            InventoryTags.shelf("sv3pt5")
        ).performScrollToNode(hasTestTag(InventoryTags.seeAll("sv3pt5")))
        composeRule.onNodeWithText("Voir tout").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.seeAll("sv3pt5")).performClick()

        assertEquals(listOf("sv3pt5"), opened)
    }

    @Test
    fun aRowThatShowsEveryCard_hasNoSeeAllTile() {
        show(
            ui(
                isLoading = false,
                shelves = listOf(shelf("sv3pt5", "151", Possession("a", eevee, Finish.HOLO, 1)))
            )
        )

        composeRule.onNodeWithTag(InventoryTags.seeAll("sv3pt5")).assertDoesNotExist()
    }

    @Test
    fun theExtensionsAreReadAPageAtATime_moreAndAFailureAreShownUnderTheRows() {
        var more = 0
        show(
            ui(
                isLoading = false,
                shelves = listOf(shelf("sv3pt5", "151", Possession("a", eevee, Finish.HOLO, 1))),
                hasMore = true,
                failure = RequestFailure.SERVER
            ),
            InventoryActions(inventory = CollectionListActions(onLoadMore = { more++ }))
        )

        composeRule.onNodeWithText(
            "Une erreur est survenue sur le serveur. Réessayez plus tard."
        ).assertExists()
        composeRule.onNodeWithTag(InventoryTags.MORE).performClick()
        assertEquals(1, more)
    }

    @Test
    fun noExtension_isTheEmptyInventory() {
        show(ui(isLoading = false))

        composeRule.onNodeWithTag(InventoryTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.SHELVES).assertDoesNotExist()
    }

    private fun boundsOf(tag: String) =
        composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    @Test
    fun theViewChips_areAboveTheFilters_theSameSize_andCentred() {
        show(ui(isLoading = false))

        val set = boundsOf(InventoryTags.VIEW_SET)
        val card = boundsOf(InventoryTags.VIEW_CARD)
        val filters = boundsOf(InventoryTags.FILTERS)
        val rarity = boundsOf(FilterTags.RARITY)
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot

        // « Par extension | Par carte | Filtres » come above the filters, under the search.
        assertTrue(set.bottom <= rarity.top && filters.bottom <= rarity.top)
        assertTrue(boundsOf(InventoryTags.SEARCH).bottom <= set.top)
        // The same width and height, side by side.
        assertEquals(set.width, card.width, 1f)
        assertEquals(set.width, filters.width, 1f)
        assertEquals(set.height, filters.height, 0.5f)
        assertEquals(set.top, filters.top, 0.5f)
        // Centred: as much room on the left of the first as on the right of the last.
        assertEquals(set.left - root.left, root.right - filters.right, 1f)
    }

    @Test
    fun theQuantityOrder_isInTheCardView_andOffersAscendingAndDescending() {
        val orders = mutableListOf<InventorySort?>()
        val sorts = mutableListOf<InventorySort>()
        show(
            ui(isLoading = false, filter = InventoryFilter(sort = InventorySort.NAME)),
            InventoryActions(
                inventory = CollectionListActions(
                    onQuantityOrderChange = { orders += it },
                    onSortChange = { sorts += it }
                )
            )
        )

        // « Ordre » sits on the line of the filters, the last box.
        assertEquals(
            boundsOf(FilterTags.FINISH).top,
            boundsOf(InventoryTags.QUANTITY_ORDER).top,
            0.5f
        )
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).performClick()
        composeRule.onNodeWithTag("${InventoryTags.QUANTITY_ORDER}_QUANTITY_ASC").performClick()
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).performClick()
        composeRule.onNodeWithTag("${InventoryTags.QUANTITY_ORDER}_QUANTITY").performClick()
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).performClick()
        composeRule.onNodeWithTag("${InventoryTags.QUANTITY_ORDER}_all").performClick()

        assertEquals(listOf(InventorySort.QUANTITY_ASC, InventorySort.QUANTITY), orders)
        assertEquals(listOf(InventorySort.NAME), sorts)
    }

    @Test
    fun theExtensionView_hasTheQuantityOrder_notTheQuantityFilter() {
        show(ui(isLoading = false))

        // The same ascending / descending order as « Par carte », beside Rareté and Finition.
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).assertIsDisplayed()
        composeRule.onNodeWithTag(tags.quantity).assertDoesNotExist()
    }

    @Test
    fun theExtensionQuantityOrder_offersAscendingAndDescending_ofTheExtensions() {
        val orders = mutableListOf<ShelfSort?>()
        show(
            ui(isLoading = false),
            InventoryActions(
                inventory = CollectionListActions(onShelfSortChange = {
                    orders += it
                })
            )
        )

        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).performClick()
        composeRule.onNodeWithTag("${InventoryTags.QUANTITY_ORDER}_CARDS_ASC").performClick()
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).performClick()
        composeRule.onNodeWithTag("${InventoryTags.QUANTITY_ORDER}_CARDS").performClick()
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).performClick()
        composeRule.onNodeWithTag("${InventoryTags.QUANTITY_ORDER}_all").performClick()

        assertEquals(listOf(ShelfSort.CARDS_ASC, ShelfSort.CARDS, null), orders)
    }

    @Test
    fun theChosenExtensionOrder_isShownOnItsChip_andTheExtensionViewStaysSelected() {
        show(
            ui(
                isLoading = false,
                filter = InventoryFilter(sort = InventorySort.SET, shelfSort = ShelfSort.CARDS)
            )
        )

        composeRule.onNodeWithText("Quantité ↓").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.VIEW_SET).assertIsSelected()
    }

    @Test
    fun theChosenQuantityOrder_isShownOnItsChip_andTheCardViewIsSelected() {
        show(
            ui(
                isLoading = false,
                items = listOf(Possession("a", eevee, Finish.HOLO, 1)),
                filter = InventoryFilter(sort = InventorySort.QUANTITY_ASC)
            )
        )

        composeRule.onNodeWithText("Quantité ↑").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.VIEW_CARD).assertIsSelected()
    }

    @Test
    fun theSearchField_canBeSwitchedToThePokedexNumber() {
        val fields = mutableListOf<SearchField>()
        show(
            ui(isLoading = false),
            InventoryActions(inventory = CollectionListActions(onFieldChange = { fields += it }))
        )

        composeRule.onNodeWithTag(tags.field).performClick()
        composeRule.onNodeWithTag(tags.fieldOption(SearchField.POKEDEX_NUMBER)).performClick()

        assertEquals(listOf(SearchField.POKEDEX_NUMBER), fields)
    }

    @Test
    fun theInventoryHasNoExtensionFilter_andNoSortChipOfTheDuplicates() {
        show(ui(isLoading = false))

        composeRule.onNodeWithTag(FilterTags.SET).assertDoesNotExist()
        composeRule.onNodeWithTag(tags.sort).assertDoesNotExist()
    }

    @Test
    fun theCardView_hasRarityFinishPokemonAndOrder_onOneLine_alignedOnTheViewChips() {
        show(
            ui(
                isLoading = false,
                items = listOf(Possession("a", eevee, Finish.HOLO, 1)),
                filter = InventoryFilter(sort = InventorySort.NAME)
            )
        )

        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val search = boundsOf(InventoryTags.SEARCH)
        val set = boundsOf(InventoryTags.VIEW_SET)
        val card = boundsOf(InventoryTags.VIEW_CARD)
        val rarity = boundsOf(FilterTags.RARITY)
        val finish = boundsOf(FilterTags.FINISH)
        val pokemon = boundsOf(FilterTags.POKEMON)
        val order = boundsOf(InventoryTags.QUANTITY_ORDER)
        val filters = boundsOf(InventoryTags.FILTERS)

        // The search field spans what the three view chips span.
        assertEquals(set.left, search.left, 1f)
        assertEquals(filters.right, search.right, 1f)
        assertTrue(card.right <= filters.left)
        // One line: Rareté | Finition | Pokémon | Ordre, four boxes of one size across the view chips.
        assertEquals(set.left, rarity.left, 1f)
        assertEquals(filters.right, order.right, 1f)
        assertEquals(rarity.width, finish.width, 1f)
        assertEquals(rarity.width, pokemon.width, 1f)
        assertEquals(rarity.width, order.width, 1f)
        assertEquals(rarity.top, order.top, 0.5f)
        assertEquals(rarity.bottom, order.bottom, 0.5f)
        // No quantity filter, no « Nom » chip; all of it in the middle of the screen.
        composeRule.onNodeWithTag(tags.quantity).assertDoesNotExist()
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.NAME)).assertDoesNotExist()
        assertEquals(set.left - root.left, root.right - filters.right, 1f)
    }

    @Test
    fun theExtensionView_hasRarityFinishAndQuantityFilters_ofTheSameSize() {
        show(ui(isLoading = false))

        val rarity = boundsOf(FilterTags.RARITY)
        val finish = boundsOf(FilterTags.FINISH)
        val quantity = boundsOf(InventoryTags.QUANTITY_ORDER)
        assertEquals(rarity.width, finish.width, 1f)
        assertEquals(rarity.width, quantity.width, 1f)
        assertTrue(rarity.right <= finish.left && finish.right <= quantity.left)
        // Level with each other: same top, same bottom.
        assertEquals(rarity.top, quantity.top, 0.5f)
        assertEquals(finish.top, quantity.top, 0.5f)
        assertEquals(rarity.bottom, quantity.bottom, 0.5f)
    }
}
