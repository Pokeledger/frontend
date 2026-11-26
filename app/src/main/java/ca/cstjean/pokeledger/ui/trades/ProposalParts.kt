package ca.cstjean.pokeledger.ui.trades

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import ca.cstjean.pokeledger.R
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
