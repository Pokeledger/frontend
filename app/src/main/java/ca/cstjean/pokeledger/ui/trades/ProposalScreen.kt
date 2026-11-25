package ca.cstjean.pokeledger.ui.trades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.trades.ProposalStatus
import ca.cstjean.pokeledger.domain.trades.TradeProposal
import ca.cstjean.pokeledger.ui.common.BusyLabel
import ca.cstjean.pokeledger.ui.common.DetailRow
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PillLabel
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.finishLabel

@Composable
fun ProposalRoute(
    viewModel: ProposalViewModel,
    addFriend: AddFriendViewModel,
    onBack: () -> Unit,
    onOpenOffer: (String) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val friend by addFriend.state.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle(stringResource(R.string.proposal_title), onBack = onBack)
        val proposal = state.proposal
        when {
            proposal != null -> ProposalContent(
                proposal,
                state,
                viewModel,
                friend,
                addFriend,
                onOpenOffer
            )

            state.isLoading -> LoadingLine(
                stringResource(R.string.trades_loading),
                "proposal_loading"
            )

            else -> ProblemBanner(state.loadProblem, Modifier.padding(16.dp))
        }
    }
    state.confirm?.let { action ->
        TradeConfirm(
            title = stringResource(action.title()),
            text = stringResource(action.explanation()),
            confirm = stringResource(action.label()),
            onConfirm = { viewModel.perform(action) },
            onDismiss = viewModel::dismiss
        )
    }
}

/** The cards the requester gives in return, when there are some. */
@Composable
private fun CardsInReturn(proposal: TradeProposal) {
    if (proposal.offeredCards.isEmpty()) return
    Text(stringResource(R.string.proposal_cards_in_return))
    proposal.offeredCards.forEach { offered ->
        Text(
            "${offered.card.name} · ${stringResource(
                finishLabel(offered.finish)
            )} ×${offered.quantity}"
        )
    }
}

@Composable
@Suppress("LongParameterList") // The proposal and what each participant may do.
private fun ProposalContent(
    proposal: TradeProposal,
    state: ProposalUiState,
    viewModel: ProposalViewModel,
    friend: AddFriendUiState,
    addFriend: AddFriendViewModel,
    onOpenOffer: (String) -> Unit
) {
    val other = if (state.isOwner) proposal.requester else proposal.owner
    Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DetailRow(
            stringResource(R.string.proposal_status),
            stringResource(proposalStatusLabel(proposal.status))
        )
        DetailRow(
            stringResource(
                if (state.isOwner) R.string.proposal_requester else R.string.proposal_owner
            ),
            other.username
        )
        DetailRow(stringResource(R.string.proposal_quantity_label), proposal.quantity.toString())
        state.offer?.let { offer ->
            DetailRow(
                stringResource(R.string.proposal_offer),
                "${offer.card.name} · ${stringResource(finishLabel(offer.finish))}"
            )
        }
            ?: Text(
                stringResource(R.string.proposal_offer_hidden),
                style = MaterialTheme.typography.bodySmall
            )
        CardsInReturn(proposal)
        // The two ways out of the proposal on one line, as on the offer screen.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.offer?.let { offer ->
                SecondaryPill(onClick = { onOpenOffer(offer.id) }, modifier = Modifier.weight(1f)) {
                    PillLabel(stringResource(R.string.proposal_open_offer))
                }
            }
            AddFriendButton(other.id, friend, addFriend, Modifier.weight(1f))
        }
        Text(
            stringResource(R.string.proposal_no_stock_change),
            style = MaterialTheme.typography.bodySmall
        )
        state.actions.forEach { action ->
            SecondaryPill(
                onClick = { viewModel.ask(action) },
                enabled = state.busy == null,
                modifier = Modifier.fillMaxWidth().testTag(action.tag())
            ) {
                BusyLabel(stringResource(action.label()), busy = state.busy == action)
            }
        }
        ProblemBanner(state.actionProblem)
        if (proposal.status == ProposalStatus.ACCEPTED) ContactPanel(state)
    }
}

@Composable
private fun ContactPanel(state: ProposalUiState) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().testTag(TradeTags.CONTACT)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.proposal_contact_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(R.string.proposal_contact_explanation),
                style = MaterialTheme.typography.bodySmall
            )
            state.contact?.forEach { participant ->
                Text(participant.username, fontWeight = FontWeight.Bold)
                Text(participant.contactMessage ?: stringResource(R.string.proposal_contact_none))
            }
            ProblemBanner(state.contactProblem)
        }
    }
}

private fun ProposalAction.label() = when (this) {
    ProposalAction.ACCEPT -> R.string.proposal_accept
    ProposalAction.REJECT -> R.string.proposal_reject
    ProposalAction.CANCEL -> R.string.proposal_cancel
    ProposalAction.COMPLETE -> R.string.proposal_complete
}

private fun ProposalAction.title() = when (this) {
    ProposalAction.ACCEPT -> R.string.proposal_accept_title
    ProposalAction.REJECT -> R.string.proposal_reject_title
    ProposalAction.CANCEL -> R.string.proposal_cancel_title
    ProposalAction.COMPLETE -> R.string.proposal_complete_title
}

private fun ProposalAction.explanation() = when (this) {
    ProposalAction.ACCEPT -> R.string.proposal_accept_text
    ProposalAction.REJECT -> R.string.proposal_reject_text
    ProposalAction.CANCEL -> R.string.proposal_cancel_text
    ProposalAction.COMPLETE -> R.string.proposal_complete_text
}

private fun ProposalAction.tag() = when (this) {
    ProposalAction.ACCEPT -> TradeTags.ACCEPT
    ProposalAction.REJECT -> TradeTags.REJECT
    ProposalAction.CANCEL -> TradeTags.CANCEL
    ProposalAction.COMPLETE -> TradeTags.COMPLETE
}
