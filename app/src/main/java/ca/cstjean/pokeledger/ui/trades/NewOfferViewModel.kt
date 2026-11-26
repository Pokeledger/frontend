package ca.cstjean.pokeledger.ui.trades

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.trades.TradeOffer
import ca.cstjean.pokeledger.domain.trades.TradeRefusal
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import ca.cstjean.pokeledger.domain.trades.TradeResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewOfferUiState(
    val query: String = "",
    val possessions: List<Possession> = emptyList(),
    val page: Int = 0,
    val total: Int = 0,
    val isLoading: Boolean = false,
    val loadFailure: RequestFailure? = null,
    val requestedPage: Int? = null,
    val chosen: Possession? = null,
    val quantity: String = "1",
    val isPublishing: Boolean = false,
    val problem: TradeProblem? = null,
    /** The offer once the server created it. */
    val published: TradeOffer? = null
) {
    val hasMore: Boolean get() = page > 0 && possessions.size < total
    val quantityValue: Int? get() = quantity.trim().toIntOrNull()?.takeIf { it >= 1 }
}

/**
 * « Nouvelle offre »: the user picks one of their possessions, then the copies to offer (every copy may be
 * offered, choice of the PO). Personal cards cannot be offered and are shown so. Nothing is published before the
 * tap on « Publier ».
 */
@HiltViewModel
class NewOfferViewModel @Inject constructor(
    private val inventory: InventoryRepository,
    private val trades: TradeRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow(NewOfferUiState())
    val state: StateFlow<NewOfferUiState> = mutableState.asStateFlow()
    private var job: Job? = null

    fun open() {
        if (mutableState.value.page == 0) load(page = 1)
    }

    fun changeQuery(value: String) {
        mutableState.update {
            it.copy(query = value, possessions = emptyList(), page = 0, total = 0)
        }
        // One request once the typing pauses, not one per key; the old results are gone at once.
        load(page = 1, debounce = true)
    }

    fun loadMore() {
        val current = mutableState.value
        if (!current.isLoading) load(current.requestedPage ?: (current.page + 1))
    }

    private fun load(page: Int, debounce: Boolean = false) {
        job?.cancel()
        mutableState.update {
            it.copy(isLoading = true, loadFailure = null, requestedPage = page)
        }
        job = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MILLIS)
            val filter = InventoryFilter(text = mutableState.value.query)
            when (val result = inventory.list(page, filter, PAGE_SIZE)) {
                is InventoryResult.Success -> mutableState.update { current ->
                    val read = result.possessions
                    current.copy(
                        possessions = if (page ==
                            1
                        ) {
                            read.items
                        } else {
                            current.possessions + read.items
                        },
                        page = read.page,
                        total = read.total,
                        isLoading = false,
                        requestedPage = null
                    )
                }

                is InventoryResult.Failed -> mutableState.update {
                    it.copy(isLoading = false, loadFailure = result.failure)
                }
            }
        }
    }

    fun choose(possession: Possession?) {
        mutableState.update { it.copy(chosen = possession, quantity = "1", problem = null) }
    }

    fun changeQuantity(value: String) {
        mutableState.update {
            it.copy(quantity = value.filter(Char::isDigit).take(MAX_DIGITS), problem = null)
        }
    }

    fun publish() {
        val current = mutableState.value
        val chosen = current.chosen
        val quantity = current.quantityValue
        if (chosen == null || current.isPublishing) return
        if (quantity == null || quantity > chosen.quantity || chosen.card.isLocal) {
            mutableState.update { it.copy(problem = TradeProblem.Refused(TradeRefusal.INVALID)) }
        } else {
            send(chosen, quantity)
        }
    }

    private fun send(chosen: Possession, quantity: Int) {
        viewModelScope.launch {
            mutableState.update { it.copy(isPublishing = true, problem = null) }
            when (val result = trades.publishOffer(chosen.id, quantity)) {
                is TradeResult.Success -> mutableState.update {
                    it.copy(isPublishing = false, published = result.value)
                }

                else -> mutableState.update {
                    it.copy(isPublishing = false, problem = result.problem())
                }
            }
        }
    }

    private companion object {
        const val PAGE_SIZE = 20
        const val SEARCH_DEBOUNCE_MILLIS = 300L
        const val MAX_DIGITS = 6
    }
}
