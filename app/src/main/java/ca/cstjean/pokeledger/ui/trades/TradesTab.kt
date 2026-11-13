package ca.cstjean.pokeledger.ui.trades

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import ca.cstjean.pokeledger.domain.catalog.CatalogCard

/** What is open in the Échanges tab, over its lists; [visit] gives each opening its own ViewModel. */
data class TradesTabState(
    val offerId: String?,
    val proposalId: String?,
    val newOfferOpen: Boolean,
    val profileId: String?,
    val visit: Int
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

/** The Échanges tab (N3.5–N3.9): the lists, and over them a profile, an offer, a proposal or a new offer. */
@Composable
fun TradesTab(
    state: TradesTabState,
    trades: TradesViewModel,
    addFriend: AddFriendViewModel,
    callbacks: TradesTabCallbacks
) {
    when {
        state.profileId != null -> {
            val viewModel =
                hiltViewModel<PublicProfileViewModel>(key = "public-profile-${state.visit}")
            LaunchedEffect(state.profileId) { viewModel.open(state.profileId) }
            PublicProfileRoute(viewModel, onBack = callbacks.closeProfile)
        }

        state.offerId != null -> {
            val viewModel = hiltViewModel<OfferViewModel>(key = "offer-${state.visit}")
            LaunchedEffect(state.offerId) { viewModel.open(state.offerId) }
            OfferRoute(
                viewModel,
                addFriend,
                OfferActions(
                    onBack = callbacks.closeOffer,
                    onOpenProfile = callbacks.openProfile,
                    onOpenCard = callbacks.openCard
                )
            )
        }

        state.proposalId != null -> {
            val viewModel = hiltViewModel<ProposalViewModel>(key = "proposal-${state.visit}")
            LaunchedEffect(state.proposalId) { viewModel.open(state.proposalId) }
            ProposalRoute(
                viewModel,
                addFriend,
                onBack = callbacks.closeProposal,
                onOpenOffer = callbacks.openOffer
            )
        }

        state.newOfferOpen -> NewOfferRoute(
            hiltViewModel<NewOfferViewModel>(key = "new-offer-${state.visit}"),
            onClose = callbacks.closeNewOffer,
            onPublished = callbacks.published
        )

        else -> TradesRoute(
            trades,
            TradesActions(
                onOpenOffer = callbacks.openOffer,
                onOpenProposal = callbacks.openProposal,
                onNewOffer = callbacks.openNewOffer
            )
        )
    }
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
