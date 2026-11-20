package ca.cstjean.pokeledger.ui.trades

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import ca.cstjean.pokeledger.domain.catalog.CatalogCard

/** What is open in the Échanges tab, over its lists; [visit] gives each opening its own ViewModel. */
data class TradesTabState(
    val offerId: String?,
    val proposalId: String?,
    val newOfferOpen: Boolean,
    val profileId: String?,
    val visit: Int,
    val session: String,
    val offerVisit: Int = visit
)

data class TradesTabCallbacks(
    val openOffer: (String) -> Unit,
    val openProposal: (String) -> Unit,
    val openProfile: (String) -> Unit,
    val openCard: (CatalogCard) -> Unit,
    val openNewOffer: () -> Unit,
    val closeOffer: () -> Unit,
    val closeProposal: () -> Unit,
    val closeProfile: () -> Unit,
    val closeNewOffer: () -> Unit,
    val published: (String) -> Unit
)

/** The Échanges tab: the lists, and over them a profile, an offer, a proposal or a new offer. */
@Composable
fun TradesTab(
    state: TradesTabState,
    trades: TradesViewModel,
    addFriend: AddFriendViewModel,
    callbacks: TradesTabCallbacks
) {
    var socialSection by rememberSaveable(state.session) { mutableStateOf(0) }
    when {
        state.profileId != null -> {
            val viewModel =
                hiltViewModel<PublicProfileViewModel>(
                    key = "public-profile-${state.session}-${state.visit}"
                )
            LaunchedEffect(state.profileId) { viewModel.open(state.profileId) }
            PublicProfileRoute(viewModel, onBack = callbacks.closeProfile, binders = {
                SharedBinders(
                    it,
                    hiltViewModel(key = "shared-${state.session}-${state.visit}-${it.id}")
                )
            })
        }

        state.offerId != null -> OfferTab(
            state.copy(visit = state.offerVisit),
            addFriend,
            callbacks
        )

        state.proposalId != null -> {
            val viewModel =
                hiltViewModel<ProposalViewModel>(key = "proposal-${state.session}-${state.visit}")
            LaunchedEffect(state.proposalId) { viewModel.open(state.proposalId) }
            ProposalRoute(
                viewModel,
                addFriend,
                onBack = callbacks.closeProposal,
                onOpenOffer = callbacks.openOffer
            )
        }

        state.newOfferOpen -> NewOfferRoute(
            hiltViewModel<NewOfferViewModel>(key = "new-offer-${state.session}-${state.visit}"),
            onClose = callbacks.closeNewOffer,
            onPublished = callbacks.published
        )

        else -> SocialHome(state.session, callbacks.openProfile, socialSection, {
            socialSection = it
        }) {
            TradesRoute(
                trades,
                TradesActions(
                    onOpenOffer = callbacks.openOffer,
                    onOpenProposal = callbacks.openProposal,
                    onNewOffer = callbacks.openNewOffer
                ),
                embedded = true
            )
        }
    }
}

@Composable
private fun OfferTab(
    state: TradesTabState,
    addFriend: AddFriendViewModel,
    callbacks: TradesTabCallbacks
) {
    val viewModel =
        hiltViewModel<OfferViewModel>(key = "offer-${state.session}-${state.visit}")
    LaunchedEffect(state.offerId) { state.offerId?.let(viewModel::open) }
    val picker = hiltViewModel<ProposalCardsViewModel>(
        key = "proposal-cards-${state.session}-${state.visit}"
    )
    OfferRoute(
        viewModel,
        addFriend,
        OfferActions(
            onBack = callbacks.closeOffer,
            onOpenProfile = callbacks.openProfile,
            onOpenCard = callbacks.openCard
        ),
        picker = picker,
        inventoryContent = {
            ProposalInventoryRoute(
                picker,
                hiltViewModel(key = "proposal-inventory-${state.session}-${state.visit}"),
                hiltViewModel(key = "proposal-set-${state.session}-${state.visit}"),
                hiltViewModel(key = "proposal-card-${state.session}-${state.visit}")
            )
        }
    )
}

data class TradesActions(
    val onOpenOffer: (String) -> Unit,
    val onOpenProposal: (String) -> Unit,
    val onNewOffer: () -> Unit
)

data class OfferActions(
    val onBack: () -> Unit,
    val onOpenProfile: (String) -> Unit,
    val onOpenCard: (CatalogCard) -> Unit
)
