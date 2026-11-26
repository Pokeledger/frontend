package ca.cstjean.pokeledger.ui.trades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.trades.OfferStatus
import ca.cstjean.pokeledger.domain.trades.ProposalStatus
import ca.cstjean.pokeledger.domain.trades.TradeProposal
import ca.cstjean.pokeledger.ui.common.ChipTone
import ca.cstjean.pokeledger.ui.common.StatusChip

/** The state of a proposal as a label whose colour follows it: waiting, agreed, done or closed. */
@Composable
fun ProposalStatusChip(status: ProposalStatus, modifier: Modifier = Modifier) {
    StatusChip(
        stringResource(proposalStatusLabel(status)),
        modifier,
        tone = when (status) {
            ProposalStatus.PENDING -> ChipTone.WAITING
            ProposalStatus.ACCEPTED, ProposalStatus.COMPLETED -> ChipTone.POSITIVE
            ProposalStatus.REJECTED, ProposalStatus.CANCELLED -> ChipTone.NEGATIVE
        }
    )
}

/** « 1 exemplaire demandé · 2 cartes en échange »: what a proposal asks, and what it gives when it does. */
@Composable
fun proposalSummary(proposal: TradeProposal): String {
    val asked = pluralStringResource(R.plurals.proposal_asked, proposal.quantity, proposal.quantity)
    val given = proposal.offeredCards.sumOf { it.quantity }
    return if (given == 0) {
        asked
    } else {
        "$asked · " + pluralStringResource(R.plurals.proposal_given, given, given)
    }
}

/** The state of an offer as a coloured label: active, unavailable for now, or withdrawn. */
@Composable
fun OfferStatusChip(status: OfferStatus, modifier: Modifier = Modifier) {
    StatusChip(
        stringResource(offerStatusLabel(status)),
        modifier,
        tone = when (status) {
            OfferStatus.ACTIVE -> ChipTone.POSITIVE
            OfferStatus.UNAVAILABLE -> ChipTone.WAITING
            OfferStatus.WITHDRAWN -> ChipTone.NEGATIVE
        }
    )
}

/** A block of a trade screen (an offer, a proposal, an action): a rounded panel on the background. */
@Composable
fun TradePanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}
