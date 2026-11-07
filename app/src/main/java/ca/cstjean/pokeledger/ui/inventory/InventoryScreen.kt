@file:Suppress("TooManyFunctions") // One screen: a function per part of it.

package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.SetShelf
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardFilterActions
import ca.cstjean.pokeledger.ui.common.CardFilterRow
import ca.cstjean.pokeledger.ui.common.CardFilterValues
import ca.cstjean.pokeledger.ui.common.CardTile
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.FilterChipMenu
import ca.cstjean.pokeledger.ui.common.FilterOption
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PillButton
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SearchPill
import ca.cstjean.pokeledger.ui.common.ownedSummary
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/** Test tags of the Collection screen. */
object InventoryTags {
    const val ADD = "inventory_add"
    const val SEARCH = "inventory_search"
    const val TAB_INVENTORY = "collection_tab_inventory"
    const val TAB_BINDERS = "collection_tab_binders"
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

    fun sort(sort: InventorySort) = "inventory_sort_${sort.apiValue}"

    fun header(key: String) = "inventory_set_$key"

    fun shelf(key: String) = "inventory_shelf_$key"

    fun seeAll(key: String) = "inventory_see_all_$key"

    fun card(id: String) = "inventory_card_$id"
}

/** Callbacks of [InventoryScreen], grouped so the screen stays independent from the ViewModel. */
data class InventoryActions(
    val onAdd: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onOpenCard: (OwnedCard) -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onRarityChange: (String?) -> Unit = {},
    val onFinishChange: (Finish?) -> Unit = {},
    val onClearFilters: () -> Unit = {},
    val onSelectSection: (CollectionSection) -> Unit = {},
    val onViewChange: (byCard: Boolean) -> Unit = {},
    val onSortChange: (InventorySort) -> Unit = {},
    val onQuantityOrderChange: (InventorySort?) -> Unit = {},
    val onOpenSet: (SetShelf) -> Unit = {}
)

/** The Collection tab bound to [InventoryViewModel]. The caller reads the list again when it shows it. */
@Composable
fun InventoryRoute(
    viewModel: InventoryViewModel,
    onAdd: () -> Unit,
    onOpenCard: (OwnedCard) -> Unit,
    onOpenSet: (SetShelf) -> Unit,
    bindersContent: @Composable () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    InventoryScreen(
        state = state,
        actions = InventoryActions(
            onAdd = onAdd,
            onRetry = viewModel::refresh,
            onLoadMore = viewModel::loadMore,
            onOpenCard = onOpenCard,
            onNameChange = viewModel::onNameChange,
            onRarityChange = viewModel::onRarityChange,
            onFinishChange = viewModel::onFinishChange,
            onClearFilters = viewModel::clearFilters,
            onSelectSection = viewModel::selectSection,
            onViewChange = viewModel::onViewChange,
            onSortChange = viewModel::onSortChange,
            onQuantityOrderChange = viewModel::onQuantityOrderChange,
            onOpenSet = onOpenSet
        ),
        bindersContent = bindersContent
    )
}

/** « Collection » of the Évoli mock-up: the Inventaire and Classeur tabs. */
@Composable
fun InventoryScreen(
    state: InventoryUiState,
    actions: InventoryActions,
    modifier: Modifier = Modifier,
    bindersContent: @Composable () -> Unit = {}
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenTitle(
            text = stringResource(R.string.collection_title),
            // « + Ajouter » adds a card to the inventory: it has no place on the Classeur tab.
            action = if (state.section == CollectionSection.INVENTORY) {
                {
                    PillButton(
                        text = stringResource(R.string.inventory_add),
                        onClick = actions.onAdd,
                        tag = InventoryTags.ADD
                    )
                }
            } else {
                null
            }
        )
        CollectionTabs(
            selected = state.section.ordinal,
            onSelect = { actions.onSelectSection(CollectionSection.entries[it]) }
        )
        if (state.section == CollectionSection.INVENTORY) {
            InventoryTab(state, actions)
        } else {
            bindersContent()
        }
    }
}

@Composable
private fun CollectionTabs(selected: Int, onSelect: (Int) -> Unit) {
    PrimaryTabRow(
        selectedTabIndex = selected,
        containerColor = MaterialTheme.colorScheme.background,
        indicator = {
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier.tabIndicatorOffset(selected, matchContentSize = false),
                color = MaterialTheme.colorScheme.primary,
                width = 120.dp
            )
        },
        divider = {}
    ) {
        listOf(
            R.string.collection_tab_inventory to InventoryTags.TAB_INVENTORY,
            R.string.collection_tab_binders to InventoryTags.TAB_BINDERS
        ).forEachIndexed { index, (label, tag) ->
            Tab(
                selected = index == selected,
                onClick = { onSelect(index) },
                selectedContentColor = MaterialTheme.colorScheme.onBackground,
                unselectedContentColor = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.testTag(tag),
                text = {
                    Text(
                        text = stringResource(label),
                        fontWeight = if (index == selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            )
        }
    }
}

@Composable
private fun InventoryTab(state: InventoryUiState, actions: InventoryActions) {
    Column(
        modifier = Modifier.fillMaxSize().padding(top = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Every control has the same width and sits in the middle, so their edges line up.
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .widthIn(max = CONTROLS_WIDTH.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            SearchPill(
                value = state.filter.name,
                onValueChange = actions.onNameChange,
                placeholder = stringResource(R.string.inventory_search),
                tag = InventoryTags.SEARCH
            )
            // « Par extension | Par carte » above the filters, then the filters and the order by quantity.
            ViewChoice(state.filter.sort, actions)
            CardFilterRow(
                values = CardFilterValues(
                    sets = emptyList(),
                    setId = null,
                    rarity = state.filter.rarity,
                    finish = state.filter.finish
                ),
                actions = CardFilterActions(
                    onSet = null,
                    onRarity = actions.onRarityChange,
                    onFinish = actions.onFinishChange
                ),
                extra = { QuantityOrder(state.filter.sort, actions, Modifier.weight(1f)) },
                fill = true
            )
            CardSorts(state.filter.sort, actions)
        }
        Box(modifier = Modifier.weight(1f)) { InventoryContent(state, actions) }
    }
}

// « Par extension | Par carte »: two choices of the same size, centred.
@Composable
private fun ViewChoice(sort: InventorySort, actions: InventoryActions) {
    val byCard = sort != InventorySort.SET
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

// Next to Rareté and Finition: the cards in order of copies owned, fewest first or most first.
@Composable
private fun QuantityOrder(sort: InventorySort, actions: InventoryActions, modifier: Modifier) {
    FilterChipMenu(
        label = stringResource(R.string.inventory_quantity),
        selected = sort.takeIf { it == InventorySort.QUANTITY || it == InventorySort.QUANTITY_ASC },
        options = listOf(
            FilterOption<InventorySort>(null, stringResource(R.string.inventory_quantity_default)),
            FilterOption(
                InventorySort.QUANTITY_ASC,
                stringResource(R.string.inventory_quantity_asc),
                shortLabel = stringResource(R.string.inventory_quantity_asc_short)
            ),
            FilterOption(
                InventorySort.QUANTITY,
                stringResource(R.string.inventory_quantity_desc),
                shortLabel = stringResource(R.string.inventory_quantity_desc_short)
            )
        ),
        onSelect = actions.onQuantityOrderChange,
        tag = InventoryTags.QUANTITY_ORDER,
        modifier = modifier,
        fill = true
    )
}

// « Par carte »: how the cards are sorted (the order by quantity has its own chip beside the filters).
@Composable
private fun CardSorts(sort: InventorySort, actions: InventoryActions) {
    if (sort == InventorySort.SET) return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
    ) {
        Text(
            text = stringResource(R.string.inventory_sort_label),
            style = MaterialTheme.typography.labelLarge
        )
        // The same two halves as « Par extension | Par carte »: the gap between them lines up with theirs.
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(
                InventorySort.NAME to R.string.inventory_sort_name,
                InventorySort.RARITY to R.string.inventory_sort_rarity
            ).forEach { (option, label) ->
                ViewChip(
                    label = stringResource(label),
                    selected = sort == option,
                    tag = InventoryTags.sort(option),
                    onClick = { actions.onSortChange(option) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun InventoryContent(state: InventoryUiState, actions: InventoryActions) {
    val failure = state.failure
    when {
        state.isLoading ->
            LoadingLine(stringResource(R.string.inventory_loading), InventoryTags.LOADING)

        state.isEmptyList && failure != null ->
            FailureWithRetry(failure, actions.onRetry, InventoryTags.ERROR, InventoryTags.RETRY)

        state.isEmptyList && !state.filter.isEmpty -> Column {
            InfoPanel(
                title = stringResource(R.string.inventory_no_match_title),
                message = stringResource(R.string.inventory_no_match_message),
                tag = InventoryTags.NO_MATCH
            )
            OutlinedButton(
                onClick = actions.onClearFilters,
                modifier = Modifier.padding(horizontal = 16.dp).testTag(InventoryTags.CLEAR_FILTERS)
            ) {
                Text(stringResource(R.string.inventory_clear_filters))
            }
        }

        state.isEmptyList -> InfoPanel(
            title = stringResource(R.string.inventory_empty_title),
            message = stringResource(R.string.inventory_empty_message),
            tag = InventoryTags.EMPTY
        )

        state.isByExtension -> ShelfList(state, actions)

        else -> CardGrid(state, actions)
    }
}

@Composable
private fun CardGrid(state: InventoryUiState, actions: InventoryActions) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(GRID_COLUMNS),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(state.cards, key = { it.card.id }) { owned -> OwnedTile(owned, actions.onOpenCard) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                state.failure?.let { ErrorBanner(stringResource(requestFailureMessage(it))) }
                if (state.hasMore) {
                    BusyButton(
                        text = stringResource(R.string.inventory_load_more),
                        busyText = stringResource(R.string.inventory_loading),
                        busy = state.isLoadingMore,
                        onClick = actions.onLoadMore,
                        modifier = Modifier.testTag(InventoryTags.MORE)
                    )
                }
            }
        }
    }
}

private const val GRID_COLUMNS = 3

/** The width of the controls above the list, as wide as two chips of 160 dp and the gap between them. */
private const val CONTROLS_WIDTH = 328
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

@Preview(showBackground = true)
@Composable
private fun InventoryScreenPreview() {
    PokeLedgerTheme {
        InventoryScreen(
            state = InventoryUiState(
                items = listOf(
                    Possession("1", previewCard, Finish.HOLO, 1),
                    Possession("2", previewCard, Finish.NORMAL, 1)
                ),
                isLoading = false
            ),
            actions = InventoryActions()
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun InventoryScreenEmptyDarkPreview() {
    PokeLedgerTheme(darkTheme = true) {
        InventoryScreen(state = InventoryUiState(isLoading = false), actions = InventoryActions())
    }
}
