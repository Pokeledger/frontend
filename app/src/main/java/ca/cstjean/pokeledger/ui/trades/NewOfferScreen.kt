package ca.cstjean.pokeledger.ui.trades

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FinishBadge
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SearchPill
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.cardReference
import ca.cstjean.pokeledger.ui.common.finishLabel
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

@Composable
fun NewOfferRoute(
    viewModel: NewOfferViewModel,
    onClose: () -> Unit,
    onPublished: (String) -> Unit
) {
    LaunchedEffect(viewModel) { viewModel.open() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.published) { state.published?.let { onPublished(it.id) } }
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.new_offer_title), onBack = onClose)
        val chosen = state.chosen
        if (chosen != null) {
            ChosenPossession(chosen, state, viewModel)
        } else {
            PossessionPicker(state, viewModel)
        }
    }
}

@Composable
private fun PossessionPicker(state: NewOfferUiState, viewModel: NewOfferViewModel) {
    Text(
        stringResource(R.string.new_offer_pick),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
    SearchPill(
        value = state.query,
        onValueChange = viewModel::changeQuery,
        placeholder = stringResource(R.string.new_offer_search),
        tag = TradeTags.SEARCH,
        compact = true,
        modifier = Modifier.padding(16.dp)
    )
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(state.possessions, key = { it.id }) { possession ->
            PossessionLine(possession) { viewModel.choose(possession) }
        }
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    state.isLoading -> LoadingLine(
                        stringResource(R.string.trades_loading),
                        "new_offer_loading"
                    )

                    state.loadFailure != null -> {
                        ErrorBanner(stringResource(requestFailureMessage(state.loadFailure)))
                        SecondaryPill(onClick = viewModel::loadMore) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }

                    state.page > 0 && state.possessions.isEmpty() ->
                        Text(
                            stringResource(R.string.new_offer_empty),
                            modifier = Modifier.testTag(TradeTags.EMPTY)
                        )

                    state.hasMore -> SecondaryPill(onClick = viewModel::loadMore) {
                        Text(stringResource(R.string.trade_more))
                    }
                }
            }
        }
    }
}

@Composable
private fun PossessionLine(possession: Possession, onClick: () -> Unit) {
    val local = possession.card.isLocal
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !local, role = Role.Button, onClick = onClick)
            .testTag("${TradeTags.POSSESSION}_${possession.id}")
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        CardImage(
            possession.card.imageUrl,
            possession.card.name,
            Modifier.width(44.dp),
            finish = possession.finish
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(possession.card.name, style = MaterialTheme.typography.titleMedium)
            Text(cardReference(possession.card), style = MaterialTheme.typography.bodySmall)
            FinishBadge(
                possession.finish,
                text = stringResource(
                    R.string.offer_quantity_badge,
                    stringResource(finishLabel(possession.finish)),
                    possession.quantity
                )
            )
            if (local) {
                Text(
                    stringResource(R.string.new_offer_local_refused),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun ChosenPossession(
    chosen: Possession,
    state: NewOfferUiState,
    viewModel: NewOfferViewModel
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PossessionLine(chosen) {}
        Text(
            stringResource(R.string.new_offer_quantity_hint, chosen.quantity),
            style = MaterialTheme.typography.bodySmall
        )
        QuantityField(state.quantity, viewModel::changeQuantity, enabled = !state.isPublishing)
        Text(
            stringResource(R.string.new_offer_explanation),
            style = MaterialTheme.typography.bodySmall
        )
        BusyButton(
            text = stringResource(R.string.new_offer_publish),
            busyText = stringResource(R.string.trades_busy),
            busy = state.isPublishing,
            onClick = viewModel::publish,
            modifier = Modifier.testTag(TradeTags.PUBLISH)
        )
        SecondaryPill(
            onClick = { viewModel.choose(null) },
            enabled = !state.isPublishing,
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.new_offer_other)) }
        ProblemBanner(state.problem)
    }
}
