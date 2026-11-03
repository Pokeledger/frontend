package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.Possession

/** Why a finish change did not happen; the dialog stays open so the user can pick another finish. */
sealed interface FinishError {
    data object NotAvailable : FinishError

    data object NotFound : FinishError

    data object Overflow : FinishError

    data class Request(val failure: RequestFailure) : FinishError
}

/**
 * State of the inventory screen. Three distinct situations (RM-INV-15): loading ([isLoading]), error
 * ([failure] with no [items]) and empty ([items] empty with neither of the others).
 */
data class InventoryUiState(
    val items: List<Possession> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val failure: RequestFailure? = null,
    val page: Int = 0,
    val hasMore: Boolean = false,
    val editing: Possession? = null,
    val isChangingFinish: Boolean = false,
    val finishError: FinishError? = null
)
