package ca.cstjean.pokeledger.ui.trades

import androidx.lifecycle.ViewModel
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.SetShelf
import ca.cstjean.pokeledger.domain.trades.ProposalItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SelectedProposalCard(val possession: Possession, val quantity: String = "1") {
    val value get() = quantity.toIntOrNull()?.takeIf { it in 1..possession.quantity }
}

data class ProposalCardsState(
    val open: Boolean = false,
    val card: OwnedCard? = null,
    val shelf: SetShelf? = null,
    val selected: List<SelectedProposalCard> = emptyList()
) {
    val valid get() = selected.all { it.value != null }
    val items get() = selected.mapNotNull { chosen ->
        chosen.value?.let { ProposalItem(chosen.possession.id, it) }
    }
}

/** A proposal draft; selecting inventory cards never changes the collection. */
@HiltViewModel
class ProposalCardsViewModel @Inject constructor() : ViewModel() {
    private val mutable = MutableStateFlow(ProposalCardsState())
    val state = mutable.asStateFlow()

    fun open() = mutable.update { it.copy(open = true, card = null, shelf = null) }

    fun openCard(card: OwnedCard) = mutable.update { it.copy(card = card) }

    fun openSet(shelf: SetShelf) = mutable.update { it.copy(shelf = shelf) }

    fun back() = mutable.update {
        when {
            it.card != null -> it.copy(card = null)
            it.shelf != null -> it.copy(shelf = null)
            else -> it.copy(open = false)
        }
    }

    fun select(possession: Possession) {
        if (possession.card.isLocal || possession.quantity < 1) return
        mutable.update { current ->
            if (current.selected.any { it.possession.id == possession.id }) {
                current.copy(
                    selected = current.selected.map {
                        if (it.possession.id ==
                            possession.id
                        ) {
                            it.copy(possession = possession)
                        } else {
                            it
                        }
                    },
                    open = false,
                    card = null,
                    shelf = null
                )
            } else {
                current.copy(
                    selected = current.selected + SelectedProposalCard(possession),
                    open = false,
                    card = null,
                    shelf = null
                )
            }
        }
    }

    fun quantity(id: String, value: String) = mutable.update {
        it.copy(
            selected = it.selected.map { chosen ->
                if (chosen.possession.id ==
                    id
                ) {
                    chosen.copy(quantity = value.filter(Char::isDigit))
                } else {
                    chosen
                }
            }
        )
    }

    fun remove(id: String) = mutable.update {
        it.copy(
            selected = it.selected.filterNot { chosen ->
                chosen.possession.id ==
                    id
            }
        )
    }

    fun close() = mutable.update { it.copy(open = false, card = null, shelf = null) }

    fun clear() {
        mutable.value = ProposalCardsState()
    }
}
