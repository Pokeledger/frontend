package ca.cstjean.pokeledger.ui.trades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.FinishBadge
import ca.cstjean.pokeledger.ui.common.HintText
import ca.cstjean.pokeledger.ui.common.LinkButton
import ca.cstjean.pokeledger.ui.common.PillLabel
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.cardReference

/**
 * The cards given in return, in the « Proposer un échange » panel: each chosen copy as a small card (picture,
 * name, extension and number, finish), the copies given with − and + within what is owned, and « Retirer ».
 * Then the way to add another card from the inventory.
 */
@Composable
internal fun ProposalCardsPicker(model: ProposalCardsViewModel, enabled: Boolean) {
    val state by model.state.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.proposal_cards_in_return),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        if (state.selected.isEmpty()) HintText(stringResource(R.string.proposal_cards_optional))
        state.selected.forEach { chosen -> ChosenCard(chosen, model, enabled) }
        SecondaryPill(
            onClick = model::open,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().testTag(TradeTags.PICK_CARDS)
        ) { PillLabel(stringResource(R.string.proposal_choose_inventory_cards)) }
    }
}

@Composable
private fun ChosenCard(
    chosen: SelectedProposalCard,
    model: ProposalCardsViewModel,
    enabled: Boolean
) {
    val possession = chosen.possession
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().testTag("${TradeTags.CHOSEN_CARD}_${possession.id}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CardImage(
                possession.photoUrl ?: possession.card.imageUrl,
                possession.card.name,
                Modifier.width(44.dp),
                finish = possession.finish
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    possession.card.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    cardReference(possession.card),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FinishBadge(possession.finish)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CopiesStepper(chosen, model, enabled)
                LinkButton(
                    stringResource(R.string.proposal_remove_card),
                    onClick = { model.remove(possession.id) },
                    enabled = enabled,
                    modifier = Modifier.testTag("${TradeTags.REMOVE_CARD}_${possession.id}")
                )
            }
        }
    }
}

// − 2 + under « sur 3 »: the copies given, never below 1 nor above what is owned.
@Composable
private fun CopiesStepper(
    chosen: SelectedProposalCard,
    model: ProposalCardsViewModel,
    enabled: Boolean
) {
    val id = chosen.possession.id
    val owned = chosen.possession.quantity
    val current = chosen.value ?: 1
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton(
                "−",
                stringResource(R.string.add_quantity_decrease),
                enabled = enabled && current > 1,
                tag = "${TradeTags.CHOSEN_LESS}_$id"
            ) { model.quantity(id, (current - 1).toString()) }
            Text(
                current.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(32.dp).testTag("${TradeTags.CHOSEN_COPIES}_$id")
            )
            StepButton(
                "+",
                stringResource(R.string.add_quantity_increase),
                enabled = enabled && current < owned,
                tag = "${TradeTags.CHOSEN_MORE}_$id"
            ) { model.quantity(id, (current + 1).toString()) }
        }
        Text(
            stringResource(R.string.proposal_of_available, owned),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StepButton(
    symbol: String,
    description: String,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(36.dp).testTag(tag).semantics { contentDescription = description }
    ) {
        Text(
            symbol,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}
