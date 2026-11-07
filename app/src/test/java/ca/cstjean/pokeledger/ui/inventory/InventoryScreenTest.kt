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
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.SetShelf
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
            InventoryUiState(
                isLoading = false,
                items = listOf(holo, normal, mine),
                filter = InventoryFilter(sort = InventorySort.NAME)
            ),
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
        var rarity: String? = null
        var finish: Finish? = null
        show(
            InventoryUiState(isLoading = false),
            InventoryActions(
                onNameChange = { names += it },
                onRarityChange = { rarity = it },
                onFinishChange = { finish = it }
            )
        )

        composeRule.onNodeWithTag(InventoryTags.SEARCH).performTextInput("eev")
        // No Extension chip: the view is already « Par extension ».
        composeRule.onNodeWithTag(FilterTags.SET).assertDoesNotExist()
        composeRule.onNodeWithTag(FilterTags.RARITY).performClick()
        composeRule.onNodeWithTag("${FilterTags.RARITY}_Rare").performClick()
        composeRule.onNodeWithTag(FilterTags.FINISH).performClick()
        composeRule.onNodeWithTag("${FilterTags.FINISH}_HOLO").performClick()

        assertEquals(listOf("eev"), names)
        assertEquals("Rare", rarity)
        assertEquals(Finish.HOLO, finish)
    }

    @Test
    fun aChosenFilter_showsItsValue_andCanBeCleared() {
        var rarity: String? = "Rare"
        show(
            InventoryUiState(isLoading = false, filter = InventoryFilter(rarity = "Rare")),
            InventoryActions(onRarityChange = { rarity = it })
        )

        composeRule.onNodeWithTag(FilterTags.RARITY).performClick()
        composeRule.onNodeWithTag("${FilterTags.RARITY}_all").performClick()
        assertEquals(null, rarity)
    }

    @Test
    fun moreAndAFailureOfTheNextPage_areShownUnderTheGrid() {
        var more = 0
        show(
            InventoryUiState(
                isLoading = false,
                items = listOf(holo),
                filter = InventoryFilter(sort = InventorySort.NAME),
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
                        shelves = listOf(shelf("sv3pt5", "151", eevee, holo)),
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
    fun byDefault_everyExtensionIsOneRow_withItsNameAndHowManyCards() {
        show(
            InventoryUiState(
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
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).assertIsDisplayed()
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
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.NAME)).performClick()
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.RARITY)).performClick()

        assertEquals(listOf(false, true), views)
        assertEquals(listOf(InventorySort.NAME, InventorySort.RARITY), sorts)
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
            InventoryUiState(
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
            InventoryUiState(
                isLoading = false,
                shelves = listOf(shelf("sv3pt5", "151", Possession("a", eevee, Finish.HOLO, 1)))
            ),
            InventoryActions(onOpenSet = { opened += it.key })
        )

        composeRule.onNodeWithTag(InventoryTags.header("sv3pt5")).performClick()

        assertEquals(listOf("sv3pt5"), opened)
    }

    @Test
    fun aLongRow_endsWithASeeAllTile_thatOpensTheExtensionToo() {
        val opened = mutableListOf<String>()
        val owned = cardsOf("sv3pt5", 10)
        show(
            InventoryUiState(
                isLoading = false,
                shelves = listOf(SetShelf("sv3pt5", "151", 25, OwnedCard.group(owned)))
            ),
            InventoryActions(onOpenSet = { opened += it.key })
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
            InventoryUiState(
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
            InventoryUiState(
                isLoading = false,
                shelves = listOf(shelf("sv3pt5", "151", Possession("a", eevee, Finish.HOLO, 1))),
                hasMore = true,
                failure = RequestFailure.SERVER
            ),
            InventoryActions(onLoadMore = { more++ })
        )

        composeRule.onNodeWithText(
            "Une erreur est survenue sur le serveur. Réessayez plus tard."
        ).assertExists()
        composeRule.onNodeWithTag(InventoryTags.MORE).performClick()
        assertEquals(1, more)
    }

    @Test
    fun noExtension_isTheEmptyInventory() {
        show(InventoryUiState(isLoading = false))

        composeRule.onNodeWithTag(InventoryTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.SHELVES).assertDoesNotExist()
    }

    private fun boundsOf(tag: String) =
        composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    @Test
    fun theViewChips_areAboveTheFilters_theSameSize_andCentred() {
        show(InventoryUiState(isLoading = false))

        val set = boundsOf(InventoryTags.VIEW_SET)
        val card = boundsOf(InventoryTags.VIEW_CARD)
        val rarity = boundsOf(FilterTags.RARITY)
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot

        // « Par extension | Par carte » come above « Rareté » and « Finition ».
        assertTrue(set.bottom <= rarity.top && card.bottom <= rarity.top)
        assertTrue(boundsOf(InventoryTags.SEARCH).bottom <= set.top)
        // The same width and height, side by side.
        assertEquals(set.width, card.width, 0.5f)
        assertEquals(set.height, card.height, 0.5f)
        assertEquals(set.top, card.top, 0.5f)
        // Centred: as much room on the left of the first as on the right of the second.
        assertEquals(set.left - root.left, root.right - card.right, 1f)
    }

    @Test
    fun theQuantityOrder_isBesideTheFilters_andOffersAscendingAndDescending() {
        val orders = mutableListOf<InventorySort?>()
        show(
            InventoryUiState(isLoading = false),
            InventoryActions(onQuantityOrderChange = { orders += it })
        )

        assertTrue(boundsOf(InventoryTags.QUANTITY_ORDER).left >= boundsOf(FilterTags.FINISH).right)
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).performClick()
        composeRule.onNodeWithTag("${InventoryTags.QUANTITY_ORDER}_QUANTITY_ASC").performClick()
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).performClick()
        composeRule.onNodeWithTag("${InventoryTags.QUANTITY_ORDER}_QUANTITY").performClick()
        composeRule.onNodeWithTag(InventoryTags.QUANTITY_ORDER).performClick()
        composeRule.onNodeWithTag("${InventoryTags.QUANTITY_ORDER}_all").performClick()

        assertEquals(listOf(InventorySort.QUANTITY_ASC, InventorySort.QUANTITY, null), orders)
    }

    @Test
    fun theChosenQuantityOrder_isShownOnItsChip_andTheCardViewIsSelected() {
        show(
            InventoryUiState(
                isLoading = false,
                items = listOf(Possession("a", eevee, Finish.HOLO, 1)),
                filter = InventoryFilter(sort = InventorySort.QUANTITY_ASC)
            )
        )

        composeRule.onNodeWithText("Quantité ↑").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.VIEW_CARD).assertIsSelected()
        // The sort chips next to it (name, rarity) are not the ones in use.
        composeRule.onNodeWithTag(InventoryTags.sort(InventorySort.NAME)).assertIsDisplayed()
    }

    @Test
    fun everyControl_isCentred_andTheirEdgesLineUpWithTheViewChips() {
        show(
            InventoryUiState(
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
        val quantity = boundsOf(InventoryTags.QUANTITY_ORDER)
        val byName = boundsOf(InventoryTags.sort(InventorySort.NAME))
        val byRarity = boundsOf(InventoryTags.sort(InventorySort.RARITY))

        // The search field and the three filters span exactly what the two view chips span.
        assertEquals(set.left, search.left, 1f)
        assertEquals(card.right, search.right, 1f)
        assertEquals(set.left, rarity.left, 1f)
        assertEquals(card.right, quantity.right, 1f)
        // The three filters are boxes of the same size, side by side.
        assertEquals(rarity.width, finish.width, 1f)
        assertEquals(rarity.width, quantity.width, 1f)
        assertEquals(rarity.height, quantity.height, 1f)
        assertTrue(rarity.right <= finish.left && finish.right <= quantity.left)
        // « Nom | Rareté »: the gap between the two lines up with the gap between « Par extension | Par carte ».
        assertEquals(set.left, byName.left, 1f)
        assertEquals(set.right, byName.right, 1f)
        assertEquals(card.left, byRarity.left, 1f)
        assertEquals(card.right, byRarity.right, 1f)
        assertEquals(set.height, byName.height, 1f)
        // All of it in the middle of the screen.
        assertEquals(set.left - root.left, root.right - card.right, 1f)
    }
}
