package ca.cstjean.pokeledger.ui.trades

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.trades.Direction
import ca.cstjean.pokeledger.domain.trades.OfferQuery
import ca.cstjean.pokeledger.domain.trades.TradeOffer
import ca.cstjean.pokeledger.domain.trades.TradeProposal
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TradesSection { OFFERS, MINE, PROPOSALS }

data class TradesUiState(
    val section: TradesSection = TradesSection.OFFERS,
    val query: String = "",
    val wishlistOnly: Boolean = false,
    val offers: TradeList<TradeOffer> = TradeList(),
    /** Id of the signed-in profile: needed for « Mes offres » (`ownerId`). */
    val myProfileId: String? = null,
    val mine: TradeList<TradeOffer> = TradeList(),
    val direction: Direction = Direction.INCOMING,
    val proposals: TradeList<TradeProposal> = TradeList()
)

/**
 * The Échanges tab: offers of others (filters name and « Ma wishlist »), « Mes offres », and the
 * proposals received or sent. Each list is read when shown, and again when the tab is opened.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // One function per action of the screen.
class TradesViewModel @Inject constructor(
    private val trades: TradeRepository,
    private val profiles: ProfileRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow(TradesUiState())
    val state: StateFlow<TradesUiState> = mutableState.asStateFlow()
    private var offersJob: Job? = null
    private var mineJob: Job? = null
    private var proposalsJob: Job? = null

    /** Reads the section shown again, from its first page. */
    fun open() {
        load(mutableState.value.section, page = 1)
        // To tell one's own offers in the lists; a failure here only hides the « Mon offre » mark.
        if (mutableState.value.myProfileId == null) {
            viewModelScope.launch {
                (profiles.load() as? ProfileLoadResult.Success)?.let { result ->
                    mutableState.update { it.copy(myProfileId = result.profile.id) }
                }
            }
        }
    }

    fun select(section: TradesSection) {
        mutableState.update { it.copy(section = section) }
        load(section, page = 1)
    }

    fun changeQuery(value: String) {
        mutableState.update { it.copy(query = value, offers = TradeList()) }
        load(TradesSection.OFFERS, page = 1)
    }

    fun toggleWishlist() {
        mutableState.update { it.copy(wishlistOnly = !it.wishlistOnly, offers = TradeList()) }
        load(TradesSection.OFFERS, page = 1)
    }

    fun changeDirection(direction: Direction) {
        mutableState.update { it.copy(direction = direction, proposals = TradeList()) }
        load(TradesSection.PROPOSALS, page = 1)
    }

    fun loadMore() {
        val current = mutableState.value
        val list = when (current.section) {
            TradesSection.OFFERS -> current.offers
            TradesSection.MINE -> current.mine
            TradesSection.PROPOSALS -> current.proposals
        }
        if (!list.isLoading) load(current.section, page = list.requestedPage ?: (list.page + 1))
    }

    private fun load(section: TradesSection, page: Int) {
        when (section) {
            TradesSection.OFFERS -> loadOffers(page)
            TradesSection.MINE -> loadMine(page)
            TradesSection.PROPOSALS -> loadProposals(page)
        }
    }

    // A new search cancels the one still running: its answer would show other criteria.
    private fun loadOffers(page: Int) {
        offersJob?.cancel()
        offersJob = viewModelScope.launch {
            mutableState.update { it.copy(offers = it.offers.loading(page)) }
            val current = mutableState.value
            val query = OfferQuery(
                name = current.query.trim().ifEmpty { null },
                matchesMyWishlist = current.wishlistOnly
            )
            val result = trades.offers(query, page)
            mutableState.update { it.copy(offers = it.offers.with(result) { offer -> offer.id }) }
        }
    }

    private fun loadMine(page: Int) {
        mineJob?.cancel()
        mineJob = viewModelScope.launch {
            mutableState.update { it.copy(mine = it.mine.loading(page)) }
            val me = mutableState.value.myProfileId ?: when (val result = profiles.load()) {
                is ProfileLoadResult.Success -> result.profile.id.also { id ->
                    mutableState.update { it.copy(myProfileId = id) }
                }

                ProfileLoadResult.NetworkError -> return@launch failMine(RequestFailure.NETWORK)

                ProfileLoadResult.SessionExpired -> return@launch failMine(
                    RequestFailure.SESSION_EXPIRED
                )

                ProfileLoadResult.ServerError -> return@launch failMine(RequestFailure.SERVER)
            }
            val result = trades.offers(OfferQuery(ownerId = me), page)
            mutableState.update { it.copy(mine = it.mine.with(result) { offer -> offer.id }) }
        }
    }

    private fun loadProposals(page: Int) {
        proposalsJob?.cancel()
        proposalsJob = viewModelScope.launch {
            mutableState.update { it.copy(proposals = it.proposals.loading(page)) }
            val direction = mutableState.value.direction
            val result = trades.proposals(direction, status = null, page = page)
            if (mutableState.value.direction == direction) {
                mutableState.update {
                    it.copy(proposals = it.proposals.with(result) { proposal -> proposal.id })
                }
            }
        }
    }

    private fun failMine(failure: RequestFailure) {
        mutableState.update {
            it.copy(mine = it.mine.copy(isLoading = false, problem = TradeProblem.Failed(failure)))
        }
    }
}
