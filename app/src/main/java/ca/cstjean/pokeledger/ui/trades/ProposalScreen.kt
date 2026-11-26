package ca.cstjean.pokeledger.ui.trades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.trades.ProposalStatus
import ca.cstjean.pokeledger.domain.trades.TradeOffer
import ca.cstjean.pokeledger.domain.trades.TradeProposal
import ca.cstjean.pokeledger.ui.common.BusyLabel
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.DangerPill
import ca.cstjean.pokeledger.ui.common.DetailRow
import ca.cstjean.pokeledger.ui.common.FinishBadge
import ca.cstjean.pokeledger.ui.common.HintText
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PillLabel
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.cardReference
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

/** The cards the requester gives in return, when there are some: each with its picture and finish. */
@Composable
private fun CardsInReturn(proposal: TradeProposal) {
    if (proposal.offeredCards.isEmpty()) return
    Text(
        stringResource(R.string.proposal_cards_in_return),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 4.dp)
    )
    proposal.offeredCards.forEach { offered ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CardImage(
                offered.card.imageUrl,
                offered.card.name,
                Modifier.width(36.dp),
                finish = offered.finish
            )
            Column(Modifier.weight(1f)) {
                Text(offered.card.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    cardReference(offered.card),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FinishBadge(
                offered.finish,
                text = "${stringResource(finishLabel(offered.finish))} ×${offered.quantity}"
            )
        }
    }
}

/**
 * The top of a proposal: the card asked (picture, name, extension and number, finish), then the other person
 * and the state of the proposal as a coloured label.
 */
@Composable
private fun ProposalHeader(
    proposal: TradeProposal,
    offer: TradeOffer?,
    other: PublicProfile,
    isOwner: Boolean
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (offer != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CardImage(
                        offer.card.imageUrl,
                        offer.card.name,
                        Modifier.width(72.dp),
                        finish = offer.finish
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            offer.card.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            cardReference(offer.card),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FinishBadge(offer.finish)
                    }
                }
            } else {
                HintText(stringResource(R.string.proposal_offer_hidden))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                stringResource(
                    if (isOwner) R.string.proposal_requester else R.string.proposal_owner
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileIdentity(other, Modifier.weight(1f), avatarSize = 40.dp)
                ProposalStatusChip(proposal.status)
            }
        }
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
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ProposalHeader(proposal, state.offer, other, state.isOwner)
        DetailRow(stringResource(R.string.proposal_quantity_label), proposal.quantity.toString())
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
            AddFriendButton(other, friend, addFriend, Modifier.weight(1f))
        }
        HintText(stringResource(R.string.proposal_no_stock_change))
        state.actions.forEach { action -> ActionPill(action, state, viewModel) }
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

// Accepting or completing is the way forward (filled); refusing or cancelling ends it (error colour).
@Composable
private fun ActionPill(
    action: ProposalAction,
    state: ProposalUiState,
    viewModel: ProposalViewModel
) {
    val modifier = Modifier.fillMaxWidth().testTag(action.tag())
    val enabled = state.busy == null
    val label: @Composable RowScope.() -> Unit = {
        BusyLabel(stringResource(action.label()), busy = state.busy == action)
    }
    when (action) {
        ProposalAction.ACCEPT, ProposalAction.COMPLETE ->
            PrimaryPill(onClick = { viewModel.ask(action) }, modifier, enabled, label)

        ProposalAction.REJECT, ProposalAction.CANCEL ->
            DangerPill(onClick = { viewModel.ask(action) }, modifier, enabled, label)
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
