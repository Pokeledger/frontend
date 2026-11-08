package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.inventory.CollectionSummary
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityFilter
import ca.cstjean.pokeledger.ui.common.CardFilterActions
import ca.cstjean.pokeledger.ui.common.CardFilterRow
import ca.cstjean.pokeledger.ui.common.CardFilterValues
import ca.cstjean.pokeledger.ui.common.InfoPanel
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
    const val BINDERS_SOON = "collection_binders_soon"
    const val INVENTORY = "inventory"
    const val DUPLICATES = "duplicates"
    const val SUMMARY = "duplicates_summary"
    const val SUMMARY_FAILED = "duplicates_summary_failed"

    // Tags of the Inventaire tab, kept for the existing tests and the flow.
    const val SEARCH = "inventory_search"
    const val LOADING = "inventory_loading"
    const val EMPTY = "inventory_empty"
    const val NO_MATCH = "inventory_no_match"
    const val CLEAR_FILTERS = "inventory_clear_filters"
    const val ERROR = "inventory_error"
    const val RETRY = "inventory_retry"
    const val MORE = "inventory_more"

    fun card(id: String) = "inventory_card_$id"

    fun duplicateCard(id: String) = "duplicates_card_$id"

    fun of(prefix: String, name: String) = "${prefix}_$name"
}

/** Callbacks of one list of the Collection (Inventaire or Doubles). */
data class CollectionListActions(
    val onRetry: () -> Unit = {},
    val onPullToRefresh: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onOpenCard: (OwnedCard) -> Unit = {},
    val onTextChange: (String) -> Unit = {},
    val onFieldChange: (SearchField) -> Unit = {},
    val onSetChange: (String?) -> Unit = {},
    val onRarityChange: (String?) -> Unit = {},
    val onFinishChange: (Finish?) -> Unit = {},
    val onQuantityChange: (QuantityFilter?) -> Unit = {},
    val onSortChange: (InventorySort) -> Unit = {},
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

private fun CollectionListViewModel.actions(onOpenCard: (OwnedCard) -> Unit) =
    CollectionListActions(
        onRetry = ::refresh,
        onPullToRefresh = ::pullToRefresh,
        onLoadMore = ::loadMore,
        onOpenCard = onOpenCard,
        onTextChange = ::onTextChange,
        onFieldChange = ::onFieldChange,
        onSetChange = ::onSetChange,
        onRarityChange = ::onRarityChange,
        onFinishChange = ::onFinishChange,
        onQuantityChange = ::onQuantityChange,
        onSortChange = ::onSortChange,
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
    onOpenCard: (OwnedCard) -> Unit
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
            inventory = inventory.actions(onOpenCard),
            duplicates = duplicates.actions(onOpenCard)
        )
    )
}

/** « Collection » of the Évoli mock-up: the Inventaire, Doubles and Classeur tabs. */
@Composable
fun InventoryScreen(
    tab: CollectionTab,
    inventory: InventoryUiState,
    duplicates: InventoryUiState,
    actions: InventoryActions,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenTitle(
            text = stringResource(R.string.collection_title),
            action = {
                PillButton(
                    text = stringResource(R.string.inventory_add),
                    onClick = actions.onAdd,
                    tag = InventoryTags.ADD
                )
            }
        )
        CollectionTabs(selected = tab, onSelect = actions.onSelectTab)
        when (tab) {
            CollectionTab.INVENTORY ->
                CollectionList(inventory, actions.inventory, InventoryTags.INVENTORY)

            CollectionTab.DUPLICATES ->
                CollectionList(duplicates, actions.duplicates, InventoryTags.DUPLICATES)

            CollectionTab.BINDERS -> InfoPanel(
                title = stringResource(R.string.binders_soon_title),
                message = stringResource(R.string.binders_soon_message),
                tag = InventoryTags.BINDERS_SOON
            )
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
                    R.string.collection_tab_binders to
                        InventoryTags.TAB_BINDERS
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
private fun CollectionList(
    state: InventoryUiState,
    actions: CollectionListActions,
    prefix: String
) {
    val isDuplicates = prefix == InventoryTags.DUPLICATES
    val tags = CollectionControlTags(prefix)
    Column(modifier = Modifier.fillMaxSize().padding(top = 12.dp)) {
        CollectionSearchBar(state.filter, inputErrorText(state), actions, tags)
        CardFilterRow(
            values = CardFilterValues(
                sets = state.sets,
                setId = state.filter.setId,
                rarity = state.filter.rarity,
                finish = state.filter.finish
            ),
            actions = CardFilterActions(
                onSet = actions.onSetChange,
                onRarity = actions.onRarityChange,
                onFinish = actions.onFinishChange
            ),
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            if (!isDuplicates) QuantityChip(state.filter.quantity, actions.onQuantityChange, tags)
            SortChip(state.filter.sort, actions.onSortChange, tags)
        }
        if (isDuplicates) DuplicatesSummary(state)
        PullToRefreshList(state, actions, prefix, Modifier.weight(1f))
    }
}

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
            inventory = InventoryUiState(items = previewItems, isLoading = false),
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
            inventory = InventoryUiState(isLoading = false),
            duplicates = InventoryUiState(),
            actions = InventoryActions()
        )
    }
}
