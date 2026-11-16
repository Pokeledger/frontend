@file:Suppress("TooManyFunctions") // One screen: a function per part of it.

package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.inventory.CollectionSummary
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityFilter
import ca.cstjean.pokeledger.domain.inventory.SetShelf
import ca.cstjean.pokeledger.domain.inventory.ShelfSort
import ca.cstjean.pokeledger.ui.common.CardFilterActions
import ca.cstjean.pokeledger.ui.common.CardFilterRow
import ca.cstjean.pokeledger.ui.common.CardFilterValues
import ca.cstjean.pokeledger.ui.common.FilterChipMenu
import ca.cstjean.pokeledger.ui.common.FilterOption
import ca.cstjean.pokeledger.ui.common.PillButton
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/** The tabs of the Collection screen, in their order. */
enum class CollectionTab { INVENTORY, DUPLICATES, BINDERS }

/** Test tags of the Collection screen. A tag of a list is `<prefix>_<name>` (`inventory`, `duplicates`). */
object InventoryTags {
    const val ADD = "inventory_add"
    const val TAB_INVENTORY = "collection_tab_inventory"
    const val TAB_DUPLICATES = "collection_tab_duplicates"
    const val TAB_BINDERS = "collection_tab_binders"
    const val INVENTORY = "inventory"
    const val DUPLICATES = "duplicates"
    const val SUMMARY = "duplicates_summary"
    const val SUMMARY_FAILED = "duplicates_summary_failed"

    // Tags of the Inventaire tab.
    const val SEARCH = "inventory_search"
    const val LOADING = "inventory_loading"
    const val EMPTY = "inventory_empty"
    const val NO_MATCH = "inventory_no_match"
    const val CLEAR_FILTERS = "inventory_clear_filters"
    const val ERROR = "inventory_error"
    const val RETRY = "inventory_retry"
    const val MORE = "inventory_more"
    const val SHELVES = "inventory_shelves"
    const val VIEW_SET = "inventory_view_set"
    const val VIEW_CARD = "inventory_view_card"
    const val QUANTITY_ORDER = "inventory_quantity_order"
    const val FILTERS = "inventory_filters"

    fun sort(sort: InventorySort) = "inventory_sort_${sort.apiValue}"

    fun header(key: String) = "inventory_set_$key"

    fun shelf(key: String) = "inventory_shelf_$key"

    fun seeAll(key: String) = "inventory_see_all_$key"

    fun card(id: String) = "inventory_card_$id"

    fun duplicateCard(id: String) = "duplicates_card_$id"

    fun of(prefix: String, name: String) = "${prefix}_$name"
}

/** Test tags of the export of the inventory. */
object InventoryExportTags {
    const val BUTTON = "inventory_export"
    const val STATUS = "inventory_export_status"
}

/** Callbacks of one list of the Collection (Inventaire or Doubles). */
data class CollectionListActions(
    val onRetry: () -> Unit = {},
    val onPullToRefresh: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onOpenCard: (OwnedCard) -> Unit = {},
    val onOpenSet: (SetShelf) -> Unit = {},
    val onTextChange: (String) -> Unit = {},
    val onFieldChange: (SearchField) -> Unit = {},
    val onSetChange: (String?) -> Unit = {},
    val onRequestSets: () -> Unit = {},
    val onRarityChange: (String?) -> Unit = {},
    val onFinishChange: (Finish?) -> Unit = {},
    val onPokemonChange: (Int?) -> Unit = {},
    val onToggleFilters: () -> Unit = {},
    val onQuantityChange: (QuantityFilter?) -> Unit = {},
    val onSortChange: (InventorySort) -> Unit = {},
    val onViewChange: (byCard: Boolean) -> Unit = {},
    val onQuantityOrderChange: (InventorySort?) -> Unit = {},
    val onShelfSortChange: (ShelfSort?) -> Unit = {},
    val onClearFilters: () -> Unit = {},
    val onSaveScroll: (listId: Int, index: Int, offset: Int) -> Unit = { _, _, _ -> }
)

/** Callbacks of [InventoryScreen], grouped so the screen stays independent from the ViewModels. */
data class InventoryActions(
    val onAdd: () -> Unit = {},
    val onSelectTab: (CollectionTab) -> Unit = {},
    val inventory: CollectionListActions = CollectionListActions(),
    val duplicates: CollectionListActions = CollectionListActions()
)

internal fun CollectionListViewModel.actions(
    onOpenCard: (OwnedCard) -> Unit,
    onOpenSet: (SetShelf) -> Unit = {}
) = CollectionListActions(
    onRetry = ::refresh,
    onPullToRefresh = ::pullToRefresh,
    onLoadMore = ::loadMore,
    onOpenCard = onOpenCard,
    onOpenSet = onOpenSet,
    onTextChange = ::onTextChange,
    onFieldChange = ::onFieldChange,
    onSetChange = ::onSetChange,
    onRequestSets = ::requestSets,
    onRarityChange = ::onRarityChange,
    onFinishChange = ::onFinishChange,
    onPokemonChange = ::onPokemonChange,
    onToggleFilters = ::toggleFilters,
    onQuantityChange = ::onQuantityChange,
    onSortChange = ::onSortChange,
    onViewChange = ::onViewChange,
    onQuantityOrderChange = ::onQuantityOrderChange,
    onShelfSortChange = ::onShelfSortChange,
    onClearFilters = ::clearFilters,
    onSaveScroll = ::saveScroll
)

/**
 * The Collection tab bound to its ViewModels. Each time the Collection or a tab is shown, its list is read
 * again if the inventory changed in this app (addition, edit, removal); otherwise its pages and its scroll
 * position stay. Changes made on another phone are read by « tirer pour rafraîchir ».
 */
@Composable
@Suppress("LongParameterList") // Two ViewModels, the tab kept by the caller and the navigation.
fun InventoryRoute(
    inventory: InventoryViewModel,
    duplicates: DuplicatesViewModel,
    selected: CollectionTab,
    onSelectTab: (CollectionTab) -> Unit,
    onAdd: () -> Unit,
    onOpenCard: (OwnedCard) -> Unit,
    onOpenSet: (SetShelf) -> Unit,
    exportAction: @Composable () -> Unit = {},
    exportStatus: @Composable () -> Unit = {},
    bindersContent: @Composable () -> Unit
) {
    LaunchedEffect(selected) {
        when (selected) {
            CollectionTab.INVENTORY -> inventory.onShown()
            CollectionTab.DUPLICATES -> duplicates.onShown()
            CollectionTab.BINDERS -> Unit
        }
    }
    val inventoryState by inventory.state.collectAsStateWithLifecycle()
    val duplicatesState by duplicates.state.collectAsStateWithLifecycle()
    InventoryScreen(
        tab = selected,
        inventory = inventoryState,
        duplicates = duplicatesState,
        actions = InventoryActions(
            onAdd = onAdd,
            onSelectTab = onSelectTab,
            inventory = inventory.actions(onOpenCard, onOpenSet),
            duplicates = duplicates.actions(onOpenCard)
        ),
        exportAction = exportAction,
        exportStatus = exportStatus,
        bindersContent = bindersContent
    )
}

/**
 * « Collection » of the Évoli mock-up: the Inventaire, Doubles and Classeur tabs. On the Inventaire tab,
 * « Exporter » ([exportAction]) sits beside « + Ajouter », and [exportStatus] at the top of the list.
 */
@Composable
@Suppress("LongParameterList") // The tab, a state per list, callbacks, export and Classeur slots.
fun InventoryScreen(
    tab: CollectionTab,
    inventory: InventoryUiState,
    duplicates: InventoryUiState,
    actions: InventoryActions,
    modifier: Modifier = Modifier,
    exportAction: @Composable () -> Unit = {},
    exportStatus: @Composable () -> Unit = {},
    bindersContent: @Composable () -> Unit = {}
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenTitle(
            text = stringResource(R.string.collection_title),
            // « + Ajouter » adds a card to the inventory: it has no place on the Classeur tab.
            action = if (tab != CollectionTab.BINDERS) {
                {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (tab == CollectionTab.INVENTORY) exportAction()
                        PillButton(
                            text = stringResource(R.string.inventory_add),
                            onClick = actions.onAdd,
                            tag = InventoryTags.ADD
                        )
                    }
                }
            } else {
                null
            }
        )
        CollectionTabs(selected = tab, onSelect = actions.onSelectTab)
        when (tab) {
            CollectionTab.INVENTORY -> InventoryTab(inventory, actions.inventory, exportStatus)
            CollectionTab.DUPLICATES -> DuplicatesTab(duplicates, actions.duplicates)
            CollectionTab.BINDERS -> bindersContent()
        }
    }
}

@Composable
private fun CollectionTabs(selected: CollectionTab, onSelect: (CollectionTab) -> Unit) {
    PrimaryTabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = MaterialTheme.colorScheme.background,
        indicator = {
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier.tabIndicatorOffset(selected.ordinal, matchContentSize = false),
                color = MaterialTheme.colorScheme.primary,
                width = 96.dp
            )
        },
        divider = {}
    ) {
        CollectionTab.entries.forEach { entry ->
            val (label, tag) = when (entry) {
                CollectionTab.INVENTORY ->
                    R.string.collection_tab_inventory to InventoryTags.TAB_INVENTORY

                CollectionTab.DUPLICATES ->
                    R.string.collection_tab_duplicates to InventoryTags.TAB_DUPLICATES

                CollectionTab.BINDERS ->
                    R.string.collection_tab_binders to InventoryTags.TAB_BINDERS
            }
            Tab(
                selected = entry == selected,
                onClick = { onSelect(entry) },
                selectedContentColor = MaterialTheme.colorScheme.onBackground,
                unselectedContentColor = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.testTag(tag),
                text = {
                    Text(
                        text = stringResource(label),
                        fontWeight = if (entry == selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            )
        }
    }
}

@Composable
internal fun InventoryTab(
    state: InventoryUiState,
    actions: CollectionListActions,
    exportStatus: @Composable () -> Unit
) {
    val tags = CollectionControlTags(InventoryTags.INVENTORY)
    // The controls are the first item of the list: they scroll away with the cards (P2A26E1-152).
    PullToRefreshList(
        state = state,
        actions = actions,
        prefix = InventoryTags.INVENTORY,
        modifier = Modifier.fillMaxSize()
    ) {
        // The controls span the screen, 16 dp from each edge like the title, so their edges line up.
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp)
        ) {
            exportStatus()
            // Two lines, then the filters only on demand (P2A26E1-147: the list gets the room): the search by
            // name or Pokédex number, then « Par extension | Par carte | Filtres (n) ». The filters are Rareté,
            // Finition, Pokémon and the order (by name, or by quantity, in either view).
            CollectionSearchBar(state.filter, inputErrorText(state), actions, tags, Modifier)
            ViewChoice(state, actions)
            if (state.filtersOpen) InventoryFilters(state, actions)
        }
    }
}

@Composable
private fun InventoryFilters(state: InventoryUiState, actions: CollectionListActions) {
    val byCard = state.filter.sort != InventorySort.SET
    CardFilterRow(
        values = CardFilterValues(
            sets = emptyList(),
            setId = null,
            rarity = state.filter.rarity,
            finish = state.filter.finish,
            pokemon = state.pokemon,
            pokemonNumber = state.filter.pokemon
        ),
        actions = CardFilterActions(
            onSet = null,
            onRarity = actions.onRarityChange,
            onFinish = actions.onFinishChange,
            onPokemon = actions.onPokemonChange
        ),
        extra = {
            if (byCard) {
                CardOrder(state.filter.sort, actions, Modifier.weight(1f))
            } else {
                ShelfQuantityOrder(state.filter.shelfSort, actions, Modifier.weight(1f))
            }
        },
        fill = true
    )
}

// « Par extension | Par carte | Filtres (n) »: three choices of the same size; the last one shows or hides
// the filters, and counts those in use.
@Composable
private fun ViewChoice(state: InventoryUiState, actions: CollectionListActions) {
    val byCard = state.filter.sort != InventorySort.SET
    val active = state.activeFilters
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        ViewChip(
            label = stringResource(R.string.inventory_view_by_set),
            selected = !byCard,
            tag = InventoryTags.VIEW_SET,
            onClick = { actions.onViewChange(false) },
            modifier = Modifier.weight(1f)
        )
        ViewChip(
            label = stringResource(R.string.inventory_view_by_card),
            selected = byCard,
            tag = InventoryTags.VIEW_CARD,
            onClick = { actions.onViewChange(true) },
            modifier = Modifier.weight(1f)
        )
        ViewChip(
            label = if (active > 0) {
                stringResource(R.string.inventory_filters_count, active)
            } else {
                stringResource(R.string.inventory_filters)
            },
            selected = state.filtersOpen,
            tag = InventoryTags.FILTERS,
            onClick = actions.onToggleFilters,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ViewChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = modifier.height(CHIP_HEIGHT.dp).testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center
            )
        }
    }
}

// « Par carte »: the order of the cards, by name or by copies owned (fewest or most first). Two boxes of the
// same size, like the two filters above them.
// « Par carte »: the cards by name (the default), or by the copies owned, fewest or most first.
@Composable
private fun CardOrder(sort: InventorySort, actions: CollectionListActions, modifier: Modifier) {
    QuantityMenu(
        selected = sort.takeIf { it == InventorySort.QUANTITY || it == InventorySort.QUANTITY_ASC },
        ascending = InventorySort.QUANTITY_ASC,
        descending = InventorySort.QUANTITY,
        onSelect = { order ->
            if (order ==
                null
            ) {
                actions.onSortChange(InventorySort.NAME)
            } else {
                actions.onQuantityOrderChange(order)
            }
        },
        defaultLabel = stringResource(R.string.inventory_order_name),
        modifier = modifier
    )
}

// « Par extension »: the same menu, ordering the extensions by how many cards are owned of them.
@Composable
private fun ShelfQuantityOrder(
    order: ShelfSort,
    actions: CollectionListActions,
    modifier: Modifier
) {
    QuantityMenu(
        selected = order.takeIf { it != ShelfSort.NAME },
        ascending = ShelfSort.CARDS_ASC,
        descending = ShelfSort.CARDS,
        onSelect = actions.onShelfSortChange,
        defaultLabel = stringResource(R.string.inventory_order_name),
        modifier = modifier
    )
}

@Composable
@Suppress("LongParameterList") // A Compose control: each parameter is one independent input.
private fun <T : Any> QuantityMenu(
    selected: T?,
    ascending: T,
    descending: T,
    onSelect: (T?) -> Unit,
    defaultLabel: String? = null,
    modifier: Modifier
) {
    FilterChipMenu(
        label = stringResource(R.string.inventory_order),
        selected = selected,
        options = listOf(
            FilterOption<T>(
                null,
                defaultLabel ?: stringResource(R.string.inventory_quantity_default)
            ),
            FilterOption(
                ascending,
                stringResource(R.string.inventory_quantity_asc),
                shortLabel = stringResource(R.string.inventory_quantity_asc_short)
            ),
            FilterOption(
                descending,
                stringResource(R.string.inventory_quantity_desc),
                shortLabel = stringResource(R.string.inventory_quantity_desc_short)
            )
        ),
        onSelect = onSelect,
        tag = InventoryTags.QUANTITY_ORDER,
        modifier = modifier,
        fill = true,
        chipHeight = CHIP_HEIGHT.dp
    )
}

@Composable
private fun DuplicatesTab(state: InventoryUiState, actions: CollectionListActions) {
    val tags = CollectionControlTags(InventoryTags.DUPLICATES)
    // Like the Inventaire tab, the search, the filters and the summary scroll with the cards.
    PullToRefreshList(state, actions, InventoryTags.DUPLICATES, Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            CollectionSearchBar(state.filter, inputErrorText(state), actions, tags)
            CardFilterRow(
                values = CardFilterValues(
                    sets = state.sets,
                    setId = state.filter.setId,
                    rarity = state.filter.rarity,
                    finish = state.filter.finish,
                    pokemon = state.pokemon,
                    pokemonNumber = state.filter.pokemon
                ),
                actions = CardFilterActions(
                    onSet = actions.onSetChange,
                    onRequestSets = actions.onRequestSets,
                    onRarity = actions.onRarityChange,
                    onFinish = actions.onFinishChange,
                    onPokemon = actions.onPokemonChange
                ),
                modifier = Modifier.padding(vertical = 8.dp),
                extra = { SortChip(state.filter.sort, actions.onSortChange, tags) }
            )
            Box(Modifier.padding(horizontal = 16.dp)) { DuplicatesSummary(state) }
        }
    }
}

private const val CHIP_HEIGHT = 36

private val previewCard = CatalogCard(
    id = "sv3pt5-133",
    name = "Eevee",
    collectorNumber = "133/165",
    setName = "151",
    category = CardCategory.POKEMON,
    rarity = "Common",
    availableFinishes = Finish.entries,
    isLocal = false
)

private val previewItems = listOf(
    Possession("1", previewCard, Finish.HOLO, 3, duplicates = 2),
    Possession("2", previewCard, Finish.NORMAL, 1)
)

@Preview(showBackground = true)
@Composable
private fun InventoryScreenPreview() {
    PokeLedgerTheme {
        InventoryScreen(
            tab = CollectionTab.INVENTORY,
            inventory = InventoryUiState(
                filter = InventoryFilter(sort = InventorySort.NAME),
                items = previewItems,
                hasShelves = true,
                isLoading = false
            ),
            duplicates = InventoryUiState(),
            actions = InventoryActions()
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DuplicatesScreenPreview() {
    PokeLedgerTheme {
        InventoryScreen(
            tab = CollectionTab.DUPLICATES,
            inventory = InventoryUiState(),
            duplicates = InventoryUiState(
                items = previewItems.take(1),
                isLoading = false,
                summary = CollectionSummary(copies = 3, distinctCards = 1, duplicates = 2)
            ),
            actions = InventoryActions()
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun InventoryScreenEmptyDarkPreview() {
    PokeLedgerTheme(darkTheme = true) {
        InventoryScreen(
            tab = CollectionTab.INVENTORY,
            inventory = InventoryUiState(hasShelves = true, isLoading = false),
            duplicates = InventoryUiState(),
            actions = InventoryActions()
        )
    }
}
