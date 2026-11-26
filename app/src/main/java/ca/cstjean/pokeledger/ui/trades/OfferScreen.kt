package ca.cstjean.pokeledger.ui.trades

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import ca.cstjean.pokeledger.ui.common.DetailRow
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
@Suppress("LongParameterList", "LongMethod") // The offer and the two ways to act on it.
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
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CardImage(
                offer.card.imageUrl,
                offer.card.name,
                Modifier.width(120.dp),
                finish = offer.finish
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(offer.card.name, style = MaterialTheme.typography.titleLarge)
                Text(cardReference(offer.card), style = MaterialTheme.typography.bodySmall)
                LinkButton(
                    stringResource(R.string.offer_open_card),
                    onClick = { actions.onOpenCard(offer.card) }
                )
            }
        }
        DetailRow(stringResource(R.string.offer_finish), stringResource(finishLabel(offer.finish)))
        DetailRow(stringResource(R.string.offer_quantity), offer.quantity.toString())
        DetailRow(
            stringResource(R.string.offer_status),
            stringResource(offerStatusLabel(offer.status))
        )
        if (state.isOwn) {
            DetailRow(stringResource(R.string.offer_owner), stringResource(R.string.offer_mine))
        } else {
            DetailRow(stringResource(R.string.offer_owner), profileLine(offer.owner))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryPill(
                    onClick = { actions.onOpenProfile(offer.owner.id) },
                    modifier = Modifier.testTag(TradeTags.OPEN_PROFILE)
                ) { Text(stringResource(R.string.trade_open_profile)) }
                AddFriendButton(offer.owner, friend, addFriend)
            }
        }
        Text(stringResource(R.string.offer_redacted), style = MaterialTheme.typography.bodySmall)
        // A withdrawn offer is read only: nothing to save or withdraw any more. An unavailable one is still
        // corrected by its owner.
        val active = offer.status == OfferStatus.ACTIVE
        QuantityField(
            state.quantity,
            viewModel::changeQuantity,
            enabled = !state.isBusy && offer.status != OfferStatus.WITHDRAWN
        )
        if (state.isOwn) {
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
                enabled = !state.isBusy && active,
                modifier = Modifier.fillMaxWidth().testTag(TradeTags.WITHDRAW)
            ) { PillLabel(stringResource(R.string.offer_withdraw)) }
        } else {
            Text(
                stringResource(R.string.offer_propose_explanation),
                style = MaterialTheme.typography.bodySmall
            )
            ProposalCardsPicker(picker, enabled = !state.isBusy)
            val picked by picker.state.collectAsStateWithLifecycle()
            PrimaryPill(
                enabled = !state.isBusy && picked.valid && offer.status == OfferStatus.ACTIVE,
                onClick = { viewModel.propose(picked.items) },
                modifier = Modifier.fillMaxWidth().testTag(TradeTags.PROPOSE)
            ) {
                BusyLabel(stringResource(R.string.offer_propose), busy = state.isBusy)
            }
        }
        OfferFeedback(state)
    }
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
fun QuantityField(value: String, onChange: (String) -> Unit, enabled: Boolean) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.trades_quantity)) },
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
