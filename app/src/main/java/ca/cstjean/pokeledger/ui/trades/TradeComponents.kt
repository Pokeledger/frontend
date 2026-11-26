package ca.cstjean.pokeledger.ui.trades

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.trades.OfferStatus
import ca.cstjean.pokeledger.domain.trades.ProposalStatus
import ca.cstjean.pokeledger.domain.trades.TradeOffer
import ca.cstjean.pokeledger.domain.trades.TradeRefusal
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FinishBadge
import ca.cstjean.pokeledger.ui.common.LinkButton
import ca.cstjean.pokeledger.ui.common.PillLabel
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.ProfileAvatar
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.cardReference
import ca.cstjean.pokeledger.ui.common.finishLabel
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

@StringRes
fun problemMessage(problem: TradeProblem): Int = when (problem) {
    is TradeProblem.Failed -> requestFailureMessage(problem.failure)

    is TradeProblem.Refused -> when (problem.refusal) {
        TradeRefusal.INVALID -> R.string.trade_error_invalid
        TradeRefusal.NOT_FOUND -> R.string.trade_error_not_found
        TradeRefusal.ALREADY_EXISTS -> R.string.trade_error_already_friends
        TradeRefusal.OFFER_UNAVAILABLE -> R.string.trade_error_offer_unavailable
        TradeRefusal.REVISION_CONFLICT -> R.string.trade_error_conflict
        TradeRefusal.INVALID_TRANSITION -> R.string.trade_error_transition
        TradeRefusal.CONTACT_NOT_AVAILABLE -> R.string.trade_error_contact
    }
}

@Composable
fun ProblemBanner(problem: TradeProblem?, modifier: Modifier = Modifier) {
    problem?.let {
        ErrorBanner(stringResource(problemMessage(it)), modifier.testTag(TradeTags.PROBLEM))
    }
}

@StringRes
fun proposalStatusLabel(status: ProposalStatus): Int = when (status) {
    ProposalStatus.PENDING -> R.string.proposal_status_pending
    ProposalStatus.ACCEPTED -> R.string.proposal_status_accepted
    ProposalStatus.REJECTED -> R.string.proposal_status_rejected
    ProposalStatus.CANCELLED -> R.string.proposal_status_cancelled
    ProposalStatus.COMPLETED -> R.string.proposal_status_completed
}

@StringRes
fun offerStatusLabel(status: OfferStatus): Int = when (status) {
    OfferStatus.ACTIVE -> R.string.offer_status_active
    OfferStatus.WITHDRAWN -> R.string.offer_status_withdrawn
    OfferStatus.UNAVAILABLE -> R.string.offer_status_unavailable
}

@Composable
fun profileLine(profile: PublicProfile): String = stringResource(
    R.string.trade_profile_line,
    profile.username,
    stringResource(
        if (profile.visibility == ProfileVisibility.PUBLIC) {
            R.string.profile_visibility_public
        } else {
            R.string.profile_visibility_private
        }
    )
)

/** An offer in a list: picture, card, finish, copies offered and owner. */
@Composable
fun OfferLine(
    offer: TradeOffer,
    isOwn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("${TradeTags.OFFER}_${offer.id}")
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        CardImage(
            offer.card.imageUrl,
            offer.card.name,
            Modifier.width(44.dp),
            finish = offer.finish
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(offer.card.name, style = MaterialTheme.typography.titleMedium)
            Text(
                cardReference(offer.card),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FinishBadge(
                offer.finish,
                text = stringResource(
                    R.string.offer_quantity_badge,
                    finishText(offer),
                    offer.quantity
                )
            )
            OwnerLine(offer.owner, isOwn)
        }
    }
}

@Composable
private fun finishText(offer: TradeOffer) = stringResource(finishLabel(offer.finish))

// Who offers it: their small photo and « @pseudo », or « Mon offre ». The visibility is not repeated on each line.
@Composable
private fun OwnerLine(owner: PublicProfile, isOwn: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 2.dp)
    ) {
        if (!isOwn) ProfileAvatar(owner.displayName, owner.avatarUrl, size = 20.dp)
        Text(
            if (isOwn) stringResource(R.string.offer_mine) else "@${owner.username}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** « Voir plus » under a paginated list, or the failure of its next page with a retry. */
@Composable
fun <T> ListFooter(list: TradeList<T>, onMore: () -> Unit, tag: String) {
    // Nothing to show: no empty gap under the list.
    if (!list.hasMore && list.problem == null) return
    Column(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ProblemBanner(list.problem)
        if (list.hasMore || list.problem != null) {
            SecondaryPill(
                onClick = onMore,
                enabled = !list.isLoading,
                modifier = Modifier.testTag(tag)
            ) {
                Text(
                    stringResource(
                        if (list.problem != null) R.string.action_retry else R.string.trade_more
                    )
                )
            }
        }
    }
}

/** A confirmation that names what happens and what does not (the stock never changes). */
@Composable
fun TradeConfirm(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            PrimaryPill(onClick = onConfirm, modifier = Modifier.testTag(TradeTags.CONFIRM)) {
                PillLabel(confirm)
            }
        },
        dismissButton = {
            LinkButton(stringResource(R.string.action_cancel), onClick = onDismiss)
        }
    )
}

object TradeTags {
    const val SECTION = "trades_section"
    const val SEARCH = "trades_search"
    const val WISHLIST = "trades_wishlist"
    const val OFFER = "trades_offer"
    const val PROPOSAL = "trades_proposal"
    const val MORE = "trades_more"
    const val NEW_OFFER = "trades_new_offer"
    const val QUANTITY = "trades_quantity"
    const val PROPOSE = "trades_propose"
    const val SAVE = "trades_save"
    const val WITHDRAW = "trades_withdraw"
    const val PUBLISH = "trades_publish"
    const val ACCEPT = "trades_accept"
    const val REJECT = "trades_reject"
    const val CANCEL = "trades_cancel"
    const val COMPLETE = "trades_complete"
    const val CONTACT = "trades_contact"
    const val ADD_FRIEND = "trades_add_friend"
    const val FRIEND_LINK = "trades_friend_link"
    const val OPEN_PROFILE = "trades_open_profile"
    const val CONFIRM = "trades_confirm"
    const val PROBLEM = "trades_problem"
    const val EMPTY = "trades_empty"
    const val RECIPIENT = "friends_recipient"
    const val SEND = "friends_send"
    const val POSSESSION = "trades_possession"
}
