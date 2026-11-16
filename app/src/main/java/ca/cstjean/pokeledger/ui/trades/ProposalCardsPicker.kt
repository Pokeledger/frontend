package ca.cstjean.pokeledger.ui.trades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.common.LinkButton
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.finishLabel

@Composable
internal fun ProposalCardsPicker(model: ProposalCardsViewModel, enabled: Boolean) {
    val state by model.state.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SecondaryPill(onClick = model::open, enabled = enabled) {
            Text(stringResource(R.string.proposal_choose_inventory_cards))
        }
        state.selected.forEach { chosen ->
            Text(
                "${chosen.possession.card.name} · ${stringResource(
                    finishLabel(chosen.possession.finish)
                )}"
            )
            OutlinedTextField(
                value = chosen.quantity,
                onValueChange = { model.quantity(chosen.possession.id, it) },
                label = { Text(stringResource(R.string.trades_quantity)) },
                supportingText = {
                    Text(stringResource(R.string.proposal_available, chosen.possession.quantity))
                },
                isError = chosen.value == null,
                enabled = enabled,
                singleLine = true
            )
            LinkButton(
                stringResource(R.string.proposal_remove_card),
                onClick = { model.remove(chosen.possession.id) },
                enabled = enabled
            )
        }
    }
}
