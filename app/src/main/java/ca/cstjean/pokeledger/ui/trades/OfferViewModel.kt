package ca.cstjean.pokeledger.ui.trades

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.trades.OfferStatus
import ca.cstjean.pokeledger.domain.trades.ProposalItem
import ca.cstjean.pokeledger.domain.trades.TradeOffer
import ca.cstjean.pokeledger.domain.trades.TradeRefusal
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import ca.cstjean.pokeledger.domain.trades.TradeResult
import ca.cstjean.pokeledger.domain.trades.carries
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the last action on the offer did, shown once under it. */
enum class OfferOutcome {
    PROPOSED,

    /** The proposal was created, but the server did not attach the cards offered in return. */
    PROPOSED_WITHOUT_CARDS,
    CHANGED,
    WITHDRAWN
}

data class OfferUiState(
    val offer: TradeOffer? = null,
    val isOwn: Boolean = false,
    val isLoading: Boolean = false,
    val loadProblem: TradeProblem? = null,
    /** The quantity typed: proposed (others' offer) or the new quantity offered (own offer). */
    val quantity: String = "1",
    val isBusy: Boolean = false,
    val actionProblem: TradeProblem? = null,
    val outcome: OfferOutcome? = null,
    val confirmWithdraw: Boolean = false
) {
    val quantityValue: Int? get() = quantity.trim().toIntOrNull()?.takeIf { it >= 1 }
}

/**
 * One offer: someone else's offer can be answered with a proposal of up to its quantity; one's own
 * offer can change its quantity or be withdrawn after confirmation. A refusal reads the offer again.
 */
@HiltViewModel
class OfferViewModel @Inject constructor(
    private val trades: TradeRepository,
    private val profiles: ProfileRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow(OfferUiState())
    val state: StateFlow<OfferUiState> = mutableState.asStateFlow()
    private var myId: String? = null

    fun open(offerId: String) {
        viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true, loadProblem = null) }
            if (myId == null) {
                val result = profiles.load()
                if (result !is ProfileLoadResult.Success) {
                    mutableState.value = OfferUiState(loadProblem = result.problem())
                    return@launch
                }
                myId = result.profile.id
            }
            read(offerId, keepOutcome = false)
        }
    }

    private suspend fun read(offerId: String, keepOutcome: Boolean) {
        when (val result = trades.offer(offerId)) {
            is TradeResult.Success -> mutableState.update { current ->
                val offer = result.value
                val own = offer.owner.id == myId
                current.copy(
                    offer = offer,
                    isOwn = own,
                    isLoading = false,
                    quantity = if (own) offer.quantity.toString() else current.quantity,
                    outcome = current.outcome.takeIf { keepOutcome }
                )
            }

            else -> mutableState.update {
                it.copy(offer = null, isLoading = false, loadProblem = result.problem())
            }
        }
    }

    fun changeQuantity(value: String) {
        mutableState.update {
            it.copy(quantity = value.filter(Char::isDigit).take(MAX_DIGITS), outcome = null)
        }
    }

    fun propose(offeredItems: List<ProposalItem> = emptyList()) = act { offer, quantity ->
        val result = trades.propose(offer.id, quantity, offeredItems)
        val dropped = (result as? TradeResult.Success)?.value?.carries(offeredItems) == false
        result to if (dropped) OfferOutcome.PROPOSED_WITHOUT_CARDS else OfferOutcome.PROPOSED
    }

    fun saveQuantity() = act { offer, quantity ->
        trades.changeOffer(offer, quantity) to
            OfferOutcome.CHANGED
    }

    fun askWithdraw() = mutableState.update { it.copy(confirmWithdraw = true) }

    fun dismissWithdraw() = mutableState.update { it.copy(confirmWithdraw = false) }

    fun withdraw() {
        mutableState.update { it.copy(confirmWithdraw = false) }
        act(needsQuantity = false) { offer, _ ->
            trades.withdrawOffer(offer) to
                OfferOutcome.WITHDRAWN
        }
    }

    private fun act(
        needsQuantity: Boolean = true,
        call: suspend (TradeOffer, Int) -> Pair<TradeResult<*>, OfferOutcome>
    ) {
        val current = mutableState.value
        val offer = current.offer
        val quantity = current.quantityValue
        if (offer == null || current.isBusy) return
        if (needsQuantity && quantity == null) {
            mutableState.update {
                it.copy(actionProblem = TradeProblem.Refused(TradeRefusal.INVALID))
            }
        } else {
            run(offer, quantity ?: 0, call)
        }
    }

    private fun run(
        offer: TradeOffer,
        quantity: Int,
        call: suspend (TradeOffer, Int) -> Pair<TradeResult<*>, OfferOutcome>
    ) {
        viewModelScope.launch {
            mutableState.update { it.copy(isBusy = true, actionProblem = null, outcome = null) }
            val (result, outcome) = call(offer, quantity)
            when (result) {
                is TradeResult.Success -> {
                    mutableState.update { state ->
                        state.copy(
                            isBusy = false,
                            outcome = outcome,
                            // A withdrawn offer is not read again (it may no longer be readable): its status
                            // follows the server's acknowledgement instead of still saying "active".
                            offer = state.offer?.takeIf { outcome == OfferOutcome.WITHDRAWN }
                                ?.copy(status = OfferStatus.WITHDRAWN) ?: state.offer
                        )
                    }
                    if (outcome != OfferOutcome.WITHDRAWN) read(offer.id, keepOutcome = true)
                }

                else -> {
                    mutableState.update {
                        it.copy(isBusy = false, actionProblem = result.problem())
                    }
                    // The offer changed meanwhile (quantity, withdrawal, revision): show it as it is now.
                    if (result is TradeResult.Refused && result.refusal != TradeRefusal.INVALID) {
                        read(offer.id, keepOutcome = false)
                    }
                }
            }
        }
    }

    private companion object {
        const val MAX_DIGITS = 6
    }
}
