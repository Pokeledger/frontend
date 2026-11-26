package ca.cstjean.pokeledger.ui.trades

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.trades.OfferStatus
import ca.cstjean.pokeledger.domain.trades.TradeOffer
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.BusyLabel
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.DangerPill
import ca.cstjean.pokeledger.ui.common.FinishBadge
import ca.cstjean.pokeledger.ui.common.HintText
import ca.cstjean.pokeledger.ui.common.LinkButton
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PillLabel
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.StatusChip
import ca.cstjean.pokeledger.ui.common.cardReference
import ca.cstjean.pokeledger.ui.common.finishLabel

@Composable
fun OfferRoute(
    viewModel: OfferViewModel,
    addFriend: AddFriendViewModel,
    actions: OfferActions,
    picker: ProposalCardsViewModel,
    inventoryContent: @Composable () -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Sent, with or without its cards: the draft is emptied, so that it is never sent a second time.
    LaunchedEffect(state.outcome) {
        if (state.outcome == OfferOutcome.PROPOSED ||
            state.outcome == OfferOutcome.PROPOSED_WITHOUT_CARDS
        ) {
            picker.clear()
        }
    }
    val selection by picker.state.collectAsStateWithLifecycle()
    if (selection.open) {
        inventoryContent()
        return
    }
    val friend by addFriend.state.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle(stringResource(R.string.offer_title), onBack = actions.onBack)
        val offer = state.offer
        when {
            offer != null -> OfferContent(
                offer,
                state,
                viewModel,
                friend,
                addFriend,
                actions,
                picker
            )

            state.isLoading -> LoadingLine(stringResource(R.string.trades_loading), "offer_loading")

            else -> Column(Modifier.padding(16.dp)) {
                ProblemBanner(state.loadProblem)
                if (state.outcome == OfferOutcome.WITHDRAWN) {
                    Text(stringResource(R.string.offer_withdrawn_done))
                }
            }
        }
    }
    if (state.confirmWithdraw) {
        TradeConfirm(
            title = stringResource(R.string.offer_withdraw_title),
            text = stringResource(R.string.offer_withdraw_text),
            confirm = stringResource(R.string.offer_withdraw),
            onConfirm = viewModel::withdraw,
            onDismiss = viewModel::dismissWithdraw
        )
    }
}

@Composable
@Suppress("LongParameterList") // The offer and the two ways to act on it.
private fun OfferContent(
    offer: TradeOffer,
    state: OfferUiState,
    viewModel: OfferViewModel,
    friend: AddFriendUiState,
    addFriend: AddFriendViewModel,
    actions: OfferActions,
    picker: ProposalCardsViewModel
) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OfferHeader(offer, state.isOwn, actions) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryPill(
                    onClick = { actions.onOpenProfile(offer.owner.id) },
                    modifier = Modifier.weight(1f).testTag(TradeTags.OPEN_PROFILE)
                ) { PillLabel(stringResource(R.string.trade_open_profile)) }
                AddFriendButton(offer.owner, friend, addFriend, Modifier.weight(1f))
            }
        }
        HintText(stringResource(R.string.offer_redacted))
        if (state.isOwn) {
            OwnOfferPanel(offer, state, viewModel)
        } else {
            ProposePanel(offer, state, viewModel, picker)
        }
        OfferFeedback(state)
    }
}

/**
 * The top of an offer, as on a proposal: the card (picture, name, extension and number, finish and copies
 * offered, state), then who offers it with [ownerActions] under them.
 */
@Composable
private fun OfferHeader(
    offer: TradeOffer,
    isOwn: Boolean,
    actions: OfferActions,
    ownerActions: @Composable () -> Unit
) {
    TradePanel {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CardImage(
                offer.card.imageUrl,
                offer.card.name,
                Modifier.width(96.dp),
                finish = offer.finish
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                FinishBadge(
                    offer.finish,
                    text = stringResource(
                        R.string.offer_quantity_badge,
                        stringResource(finishLabel(offer.finish)),
                        offer.quantity
                    )
                )
                OfferStatusChip(offer.status)
                LinkButton(
                    stringResource(R.string.offer_open_card),
                    onClick = { actions.onOpenCard(offer.card) }
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (isOwn) {
            Text(
                stringResource(R.string.offer_mine),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        } else {
            Text(
                stringResource(R.string.offer_owner),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ProfileIdentity(offer.owner, avatarSize = 40.dp)
            ownerActions()
        }
    }
}

// The owner changes the copies offered or withdraws the offer. A withdrawn offer is read only; an unavailable
// one is still corrected by its owner.
@Composable
private fun OwnOfferPanel(offer: TradeOffer, state: OfferUiState, viewModel: OfferViewModel) {
    TradePanel {
        PanelTitle(R.string.offer_edit_section)
        QuantityField(
            state.quantity,
            viewModel::changeQuantity,
            enabled = !state.isBusy && offer.status != OfferStatus.WITHDRAWN
        )
        BusyButton(
            text = stringResource(R.string.offer_save_quantity),
            busyText = stringResource(R.string.trades_busy),
            busy = state.isBusy,
            onClick = viewModel::saveQuantity,
            enabled = offer.status != OfferStatus.WITHDRAWN,
            modifier = Modifier.testTag(TradeTags.SAVE)
        )
        DangerPill(
            onClick = viewModel::askWithdraw,
            enabled = !state.isBusy && offer.status == OfferStatus.ACTIVE,
            modifier = Modifier.fillMaxWidth().testTag(TradeTags.WITHDRAW)
        ) { PillLabel(stringResource(R.string.offer_withdraw)) }
    }
}

// Someone else's offer: how many copies, the cards given in return, then « Proposer un échange ».
@Composable
private fun ProposePanel(
    offer: TradeOffer,
    state: OfferUiState,
    viewModel: OfferViewModel,
    picker: ProposalCardsViewModel
) {
    TradePanel {
        PanelTitle(R.string.offer_propose_section)
        // « Exemplaires demandés »: the copies of this offer, not the cards given (they have their own counts).
        QuantityField(
            state.quantity,
            viewModel::changeQuantity,
            enabled = !state.isBusy && offer.status != OfferStatus.WITHDRAWN,
            label = R.string.proposal_quantity_label
        )
        ProposalCardsPicker(picker, enabled = !state.isBusy)
        HintText(stringResource(R.string.offer_propose_explanation))
        val picked by picker.state.collectAsStateWithLifecycle()
        PrimaryPill(
            enabled = !state.isBusy && picked.valid && offer.status == OfferStatus.ACTIVE,
            onClick = { viewModel.propose(picked.items) },
            modifier = Modifier.fillMaxWidth().testTag(TradeTags.PROPOSE)
        ) {
            BusyLabel(stringResource(R.string.offer_propose), busy = state.isBusy)
        }
    }
}

@Composable
private fun PanelTitle(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )
}

/**
 * The answer to the last action, under its button. The button sits at the bottom of a long screen: the answer is
 * brought into view, otherwise it stayed under the bottom bar and the user saw nothing happen (seen on the phone).
 */
@Composable
private fun OfferFeedback(state: OfferUiState) {
    val feedback = remember { BringIntoViewRequester() }
    LaunchedEffect(state.outcome, state.actionProblem) {
        if (state.outcome != null || state.actionProblem != null) feedback.bringIntoView()
    }
    Column(
        modifier = Modifier.bringIntoViewRequester(feedback),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ProblemBanner(state.actionProblem)
        state.outcome?.let {
            Text(
                stringResource(
                    when (it) {
                        OfferOutcome.PROPOSED -> R.string.offer_proposed_done

                        OfferOutcome.PROPOSED_WITHOUT_CARDS ->
                            R.string.offer_proposed_without_cards

                        OfferOutcome.CHANGED -> R.string.offer_changed_done

                        OfferOutcome.WITHDRAWN -> R.string.offer_withdrawn_done
                    }
                ),
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun QuantityField(
    value: String,
    onChange: (String) -> Unit,
    enabled: Boolean,
    @StringRes label: Int = R.string.trades_quantity
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().testTag(TradeTags.QUANTITY)
    )
}

@Composable
fun AddFriendButton(
    profile: PublicProfile,
    state: AddFriendUiState,
    viewModel: AddFriendViewModel,
    modifier: Modifier = Modifier
) {
    val profileId = profile.id
    LaunchedEffect(profileId) { viewModel.check(profile) }
    val sent = profileId in state.sentTo
    val relationship = if (state.readsLinks) state.relationships[profileId] else "none"
    if (!sent && relationship != "none") {
        // Already linked: the link, not a request that would be refused. Unknown (or being read): nothing.
        val label = when (relationship) {
            "friend" -> R.string.social_friend
            "incoming" -> R.string.social_received
            "outgoing" -> R.string.friends_request_sent
            else -> null
        }
        label?.let { StatusChip(stringResource(it), modifier.testTag(TradeTags.FRIEND_LINK)) }
        return
    }
    Column(modifier) {
        SecondaryPill(
            onClick = { viewModel.send(profileId) },
            enabled = !sent && state.busyFor == null,
            modifier = Modifier.fillMaxWidth().testTag(TradeTags.ADD_FRIEND)
        ) {
            PillLabel(
                stringResource(if (sent) R.string.friends_request_sent else R.string.friends_add)
            )
        }
        if (state.busyFor == null) ProblemBanner(state.problem)
    }
}
