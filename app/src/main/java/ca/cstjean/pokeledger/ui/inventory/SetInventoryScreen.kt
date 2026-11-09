package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/** Test tags of the screen of one extension. */
object SetInventoryTags {
    const val BACK = "set_inventory_back"
    const val LOADING = "set_inventory_loading"
    const val ERROR = "set_inventory_error"
    const val RETRY = "set_inventory_retry"
    const val EMPTY = "set_inventory_empty"
    const val MORE = "set_inventory_more"
    const val GRID = "set_inventory_grid"
}

/** Callbacks of [SetInventoryScreen]. */
data class SetInventoryActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onOpenCard: (OwnedCard) -> Unit = {}
)

/** The screen of one extension bound to [SetInventoryViewModel]; the caller calls `open` when it shows it. */
@Composable
fun SetInventoryRoute(
    viewModel: SetInventoryViewModel,
    onBack: () -> Unit,
    onOpenCard: (OwnedCard) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SetInventoryScreen(
        state = state,
        actions = SetInventoryActions(
            onBack = onBack,
            onRetry = viewModel::retry,
            onLoadMore = viewModel::loadMore,
            onOpenCard = onOpenCard
        )
    )
}

/** Every card the account owns of one extension, in a grid. */
@Composable
fun SetInventoryScreen(
    state: SetInventoryUiState,
    actions: SetInventoryActions,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        TextButton(
            onClick = actions.onBack,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp).testTag(SetInventoryTags.BACK)
        ) {
            Text(stringResource(R.string.action_back), color = MaterialTheme.colorScheme.secondary)
        }
        ScreenTitle(state.setName ?: stringResource(R.string.inventory_set_personal))
        val failure = state.failure
        when {
            state.isLoading ->
                LoadingLine(stringResource(R.string.inventory_loading), SetInventoryTags.LOADING)

            state.items.isEmpty() && failure != null -> FailureWithRetry(
                failure,
                actions.onRetry,
                SetInventoryTags.ERROR,
                SetInventoryTags.RETRY
            )

            state.items.isEmpty() -> InfoPanel(
                title = stringResource(R.string.inventory_set_empty_title),
                message = stringResource(R.string.inventory_set_empty_message),
                tag = SetInventoryTags.EMPTY
            )

            else -> CardsGrid(state, actions)
        }
    }
}

@Composable
private fun CardsGrid(state: SetInventoryUiState, actions: SetInventoryActions) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(GRID_COLUMNS),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag(SetInventoryTags.GRID)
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
                        modifier = Modifier.testTag(SetInventoryTags.MORE)
                    )
                }
            }
        }
    }
}

private const val GRID_COLUMNS = 3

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
private fun SetInventoryScreenPreview() {
    PokeLedgerTheme {
        SetInventoryScreen(
            state = SetInventoryUiState(
                setKey = "sv3pt5",
                setName = "151",
                items = listOf(Possession("1", previewCard, Finish.HOLO, 1)),
                isLoading = false
            ),
            actions = SetInventoryActions()
        )
    }
}
