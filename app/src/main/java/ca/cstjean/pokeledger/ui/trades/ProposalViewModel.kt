package ca.cstjean.pokeledger.ui.trades

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.trades.ProposalStatus
import ca.cstjean.pokeledger.domain.trades.TradeContact
import ca.cstjean.pokeledger.domain.trades.TradeOffer
import ca.cstjean.pokeledger.domain.trades.TradeProposal
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import ca.cstjean.pokeledger.domain.trades.TradeResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ProposalAction { ACCEPT, REJECT, CANCEL, COMPLETE }

data class ProposalUiState(
    val proposal: TradeProposal? = null,
    /** The offer answered, when it is still visible to this account; null otherwise (not an error). */
    val offer: TradeOffer? = null,
    val isOwner: Boolean = false,
    val isLoading: Boolean = false,
    val loadProblem: TradeProblem? = null,
    val busy: ProposalAction? = null,
    val actionProblem: TradeProblem? = null,
    val confirm: ProposalAction? = null,
    /** Contacts given by the server for an accepted proposal; never kept once it is no longer allowed. */
    val contact: List<TradeContact>? = null,
    val contactProblem: TradeProblem? = null
) {
    /** The actions the contract allows this participant now (choices of the PO). */
    val actions: List<ProposalAction>
        get() = when (proposal?.status) {
            ProposalStatus.PENDING -> if (isOwner) {
                listOf(ProposalAction.ACCEPT, ProposalAction.REJECT)
            } else {
                listOf(ProposalAction.CANCEL)
            }

            ProposalStatus.ACCEPTED -> listOf(ProposalAction.COMPLETE, ProposalAction.CANCEL)

            else -> emptyList()
        }
}

/**
 * One proposal, seen by its participants: accept or refuse (owner), cancel (requester while pending,
 * either participant once accepted), mark the trade done in person (either participant once accepted). The
 * contact is read from the server only when accepted, and forgotten as soon as the server withholds it.
 */
@HiltViewModel
class ProposalViewModel @Inject constructor(
    private val trades: TradeRepository,
    private val profiles: ProfileRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProposalUiState())
    val state: StateFlow<ProposalUiState> = mutableState.asStateFlow()
    private var myId: String? = null

    fun open(proposalId: String) {
        viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true, loadProblem = null) }
            if (myId == null) {
                val result = profiles.load()
                if (result !is ProfileLoadResult.Success) {
                    mutableState.value = ProposalUiState(loadProblem = result.problem())
                    return@launch
                }
                myId = result.profile.id
            }
            read(proposalId)
        }
    }

    private suspend fun read(proposalId: String) {
        when (val result = trades.proposal(proposalId)) {
            is TradeResult.Success -> show(result.value)

            else -> mutableState.update {
                ProposalUiState(loadProblem = result.problem())
            }
        }
    }

    private suspend fun show(proposal: TradeProposal) {
        mutableState.update {
            it.copy(proposal = proposal, isOwner = proposal.owner.id == myId, isLoading = false)
        }
        val offer = (trades.offer(proposal.offerId) as? TradeResult.Success)?.value
        mutableState.update { it.copy(offer = offer) }
        if (proposal.status == ProposalStatus.ACCEPTED) {
            val contact = trades.contact(proposal.id)
            mutableState.update {
                it.copy(
                    contact = (contact as? TradeResult.Success)?.value,
                    contactProblem = contact.problem()
                )
            }
        } else {
            mutableState.update { it.copy(contact = null, contactProblem = null) }
        }
    }

    fun ask(action: ProposalAction) = mutableState.update { it.copy(confirm = action) }

    fun dismiss() = mutableState.update { it.copy(confirm = null) }

    fun perform(action: ProposalAction) {
        val proposal = mutableState.value.proposal ?: return
        if (mutableState.value.busy != null) return
        viewModelScope.launch {
            mutableState.update { it.copy(confirm = null, busy = action, actionProblem = null) }
            val result = when (action) {
                ProposalAction.ACCEPT -> trades.accept(proposal)
                ProposalAction.REJECT -> trades.reject(proposal)
                ProposalAction.CANCEL -> trades.cancel(proposal)
                ProposalAction.COMPLETE -> trades.complete(proposal)
            }
            mutableState.update { it.copy(busy = null, actionProblem = result.problem()) }
            // Success or refusal (conflict, offer unavailable): what the server holds now is shown.
            if (result is TradeResult.Success) {
                show(result.value)
            } else {
                read(proposal.id)
                // The other participant confirmed first: the trade is done, which is what was asked.
                val done = mutableState.value.proposal?.status == ProposalStatus.COMPLETED
                if (action == ProposalAction.COMPLETE && done) {
                    mutableState.update { it.copy(actionProblem = null) }
                }
            }
        }
    }
}
