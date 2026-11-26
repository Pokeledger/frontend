package ca.cstjean.pokeledger.ui.trades

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.trades.Direction
import ca.cstjean.pokeledger.domain.trades.TradeOffer
import ca.cstjean.pokeledger.domain.trades.TradeProposal
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PillButton
import ca.cstjean.pokeledger.ui.common.PillLabel
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.ProfileAvatar
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SearchPill

/** [embedded]: under the title and sections of Social, which already name the screen. */
@Composable
fun TradesRoute(viewModel: TradesViewModel, actions: TradesActions, embedded: Boolean = false) {
    LaunchedEffect(viewModel) { viewModel.open() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    TradesScreen(state, viewModel, actions, embedded)
}

@Composable
private fun TradesScreen(
    state: TradesUiState,
    viewModel: TradesViewModel,
    actions: TradesActions,
    embedded: Boolean
) {
    val newOffer: (@Composable () -> Unit)? = if (state.section == TradesSection.MINE) {
        {
            PillButton(
                stringResource(R.string.trades_new_offer),
                actions.onNewOffer,
                TradeTags.NEW_OFFER
            )
        }
    } else {
        null
    }
    Column(modifier = Modifier.fillMaxSize()) {
        // In Social, no second « Échanges » title: the « + Nouvelle offre » action goes inside « Mes offres », under
        // the sections, so the sections never move from one tab to the other.
        if (!embedded) {
            ScreenTitle(stringResource(R.string.trades_title), action = newOffer)
        }
        // Chips under the tabs of Social: a second row of big buttons made the screen hard to read.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag(TradeTags.SECTION),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TradesSection.entries.forEach { section ->
                FilterChip(
                    selected = state.section == section,
                    onClick = { viewModel.select(section) },
                    label = { Text(stringResource(section.label())) },
                    modifier = Modifier.testTag("${TradeTags.SECTION}_${section.name.lowercase()}")
                )
            }
        }
        when (state.section) {
            TradesSection.OFFERS -> OffersSection(state, viewModel, actions)
            TradesSection.MINE -> MineSection(state, viewModel, actions, newOfferInside = embedded)
            TradesSection.PROPOSALS -> ProposalsSection(state, viewModel, actions)
        }
    }
}

@Composable
private fun OffersSection(
    state: TradesUiState,
    viewModel: TradesViewModel,
    actions: TradesActions
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
        SearchPill(
            value = state.query,
            onValueChange = viewModel::changeQuery,
            placeholder = stringResource(R.string.trades_search),
            tag = TradeTags.SEARCH,
            compact = true
        )
        FilterChip(
            selected = state.wishlistOnly,
            onClick = viewModel::toggleWishlist,
            label = { Text(stringResource(R.string.trades_wishlist_filter)) },
            modifier = Modifier.testTag(TradeTags.WISHLIST)
        )
    }
    OfferList(
        list = state.offers,
        myId = state.myProfileId,
        emptyTitle = R.string.trades_offers_empty_title,
        emptyText = R.string.trades_offers_empty,
        onOpen = actions.onOpenOffer,
        onMore = viewModel::loadMore
    )
}

@Composable
private fun MineSection(
    state: TradesUiState,
    viewModel: TradesViewModel,
    actions: TradesActions,
    newOfferInside: Boolean
) {
    if (newOfferInside) {
        PrimaryPill(
            onClick = actions.onNewOffer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                .testTag(TradeTags.NEW_OFFER)
        ) { PillLabel(stringResource(R.string.trades_new_offer)) }
    }
    Text(
        stringResource(R.string.trades_mine_explanation),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(16.dp)
    )
    OfferList(
        list = state.mine,
        myId = state.myProfileId,
        emptyTitle = R.string.trades_mine_empty_title,
        emptyText = R.string.trades_mine_empty,
        onOpen = actions.onOpenOffer,
        onMore = viewModel::loadMore
    )
}

@Composable
@Suppress("LongParameterList") // A list and what each of its states shows.
private fun OfferList(
    list: TradeList<TradeOffer>,
    myId: String?,
    emptyTitle: Int,
    emptyText: Int,
    onOpen: (String) -> Unit,
    onMore: () -> Unit
) {
    when {
        !list.isLoaded && list.isLoading -> LoadingLine(
            stringResource(R.string.trades_loading),
            "trades_loading"
        )

        !list.isLoaded -> ListFooter(list, onMore, TradeTags.MORE)

        list.items.isEmpty() -> InfoPanel(
            stringResource(emptyTitle),
            stringResource(emptyText),
            TradeTags.EMPTY
        )

        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(list.items, key = { it.id }) { offer ->
                OfferLine(offer, isOwn = offer.owner.id == myId, onClick = { onOpen(offer.id) })
            }
            item { ListFooter(list, onMore, TradeTags.MORE) }
        }
    }
}

@Composable
private fun ProposalsSection(
    state: TradesUiState,
    viewModel: TradesViewModel,
    actions: TradesActions
) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Direction.entries.forEach { direction ->
            FilterChip(
                selected = state.direction == direction,
                onClick = { viewModel.changeDirection(direction) },
                label = {
                    Text(
                        stringResource(
                            if (direction == Direction.INCOMING) {
                                R.string.trades_received
                            } else {
                                R.string.trades_sent
                            }
                        )
                    )
                },
                modifier = Modifier.testTag("trades_direction_${direction.apiValue}")
            )
        }
    }
    val list = state.proposals
    when {
        !list.isLoaded && list.isLoading -> LoadingLine(
            stringResource(R.string.trades_loading),
            "trades_loading"
        )

        !list.isLoaded -> ListFooter(list, viewModel::loadMore, TradeTags.MORE)

        list.items.isEmpty() -> InfoPanel(
            stringResource(R.string.trades_proposals_empty_title),
            stringResource(R.string.trades_proposals_empty),
            TradeTags.EMPTY
        )

        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(list.items, key = { it.id }) { proposal ->
                ProposalLine(proposal, incoming = state.direction == Direction.INCOMING) {
                    actions.onOpenProposal(proposal.id)
                }
            }
            item { ListFooter(list, viewModel::loadMore, TradeTags.MORE) }
        }
    }
}

/** A proposal in a list: a card with the other person, what is asked and the state as a coloured label. */
@Composable
private fun ProposalLine(proposal: TradeProposal, incoming: Boolean, onClick: () -> Unit) {
    val other = if (incoming) proposal.requester else proposal.owner
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("${TradeTags.PROPOSAL}_${proposal.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProfileAvatar(other.displayName, other.avatarUrl, size = 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(
                        if (incoming) R.string.proposal_from else R.string.proposal_to,
                        other.username
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    proposalSummary(proposal),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ProposalStatusChip(proposal.status)
        }
    }
}

private fun TradesSection.label() = when (this) {
    TradesSection.OFFERS -> R.string.trades_section_offers
    TradesSection.MINE -> R.string.trades_section_mine
    TradesSection.PROPOSALS -> R.string.trades_section_proposals
}
