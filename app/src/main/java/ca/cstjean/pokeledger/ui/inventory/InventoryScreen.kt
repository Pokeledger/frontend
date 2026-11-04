package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardSummary
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.finishLabel
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/** Test tags of the inventory screen. */
object InventoryTags {
    const val ADD = "inventory_add"
    const val LOADING = "inventory_loading"
    const val EMPTY = "inventory_empty"
    const val ERROR = "inventory_error"
    const val RETRY = "inventory_retry"
    const val MORE = "inventory_more"
    const val DIALOG_ERROR = "inventory_dialog_error"
    const val DIALOG_CANCEL = "inventory_dialog_cancel"
    const val QUANTITY = "inventory_edit_quantity"
    const val SAVE = "inventory_edit_save"
    const val REMOVE_CONFIRM = "inventory_remove_confirm"
    const val REMOVE_CANCEL = "inventory_remove_cancel"
    const val REMOVE_ERROR = "inventory_remove_error"

    fun item(id: String) = "inventory_item_$id"

    fun changeFinish(id: String) = "inventory_change_finish_$id"

    fun remove(id: String) = "inventory_remove_$id"
}

/** Callbacks of [InventoryScreen], grouped so the screen stays independent from the ViewModel. */
data class InventoryActions(
    val onAdd: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onEdit: (Possession) -> Unit = {},
    val onDismissEdit: () -> Unit = {},
    val onSelectFinish: (Finish) -> Unit = {},
    val onChangeQuantity: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onRemove: (Possession) -> Unit = {},
    val onDismissRemove: () -> Unit = {},
    val onConfirmRemove: () -> Unit = {}
)

/** Inventory bound to [InventoryViewModel]. It reads the list again each time it is shown. */
@Composable
fun InventoryRoute(onAdd: () -> Unit, viewModel: InventoryViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { viewModel.refresh() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    InventoryScreen(
        state = state,
        actions = InventoryActions(
            onAdd = onAdd,
            onRetry = viewModel::refresh,
            onLoadMore = viewModel::loadMore,
            onEdit = viewModel::startEditing,
            onDismissEdit = viewModel::stopEditing,
            onSelectFinish = viewModel::selectFinish,
            onChangeQuantity = viewModel::changeQuantity,
            onSave = viewModel::saveEdits,
            onRemove = viewModel::startRemoving,
            onDismissRemove = viewModel::stopRemoving,
            onConfirmRemove = viewModel::confirmRemoval
        )
    )
}

@Composable
fun InventoryScreen(
    state: InventoryUiState,
    actions: InventoryActions,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.inventory_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Button(
                onClick = actions.onAdd,
                enabled = !state.isMutating,
                modifier = Modifier.fillMaxWidth().testTag(InventoryTags.ADD)
            ) {
                Text(stringResource(R.string.inventory_add))
            }
            InventoryContent(state, actions)
        }
        state.editing?.let { FinishDialog(it, state, actions) }
        state.removing?.let { RemovalDialog(it, state, actions) }
    }
}

@Composable
private fun InventoryContent(state: InventoryUiState, actions: InventoryActions) {
    val failure = state.failure
    when {
        state.isLoading -> LoadingMessage()
        state.items.isEmpty() && failure != null -> LoadFailure(failure, actions.onRetry)
        state.items.isEmpty() -> EmptyInventory()
        else -> PossessionList(state, actions)
    }
}

@Composable
private fun LoadingMessage() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .testTag(InventoryTags.LOADING)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
        Text(stringResource(R.string.inventory_loading))
    }
}

@Composable
private fun LoadFailure(failure: RequestFailure, onRetry: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag(InventoryTags.ERROR)
    ) {
        ErrorBanner(stringResource(requestFailureMessage(failure)))
        OutlinedButton(onClick = onRetry, modifier = Modifier.testTag(InventoryTags.RETRY)) {
            Text(stringResource(R.string.action_retry))
        }
    }
}

@Composable
private fun EmptyInventory() {
    // Panel of the mock-up ("Panneau" color).
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(InventoryTags.EMPTY)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.inventory_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.inventory_empty_message),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PossessionList(state: InventoryUiState, actions: InventoryActions) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.items, key = { it.id }) { possession ->
            PossessionRow(
                possession,
                onEdit = { actions.onEdit(possession) },
                onRemove = { actions.onRemove(possession) }
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                state.failure?.let {
                    ErrorBanner(stringResource(requestFailureMessage(it)))
                    OutlinedButton(
                        onClick = actions.onRetry,
                        modifier = Modifier.testTag(InventoryTags.RETRY)
                    ) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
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

@Composable
private fun PossessionRow(possession: Possession, onEdit: () -> Unit, onRemove: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(InventoryTags.item(possession.id))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CardSummary(possession.card)
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Text(
                        text = stringResource(finishLabel(possession.finish)),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.inventory_quantity, possession.quantity),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag(InventoryTags.changeFinish(possession.id))
                ) {
                    Text(
                        text = stringResource(R.string.inventory_edit),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                TextButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag(InventoryTags.remove(possession.id))
                ) {
                    Text(
                        stringResource(R.string.inventory_remove),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

private val previewCard = CatalogCard(
    id = "eevee",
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
                    Possession("1", previewCard, Finish.HOLO, 2),
                    Possession(
                        "2",
                        previewCard.copy(id = "mine", isLocal = true, setName = null),
                        Finish.NORMAL,
                        1
                    )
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
