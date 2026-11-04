package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityError

/** Why an inventory mutation did not happen; the dialog keeps the user's draft. */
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
    val quantity: String = "",
    val selectedFinish: Finish? = null,
    val quantityError: QuantityError? = null,
    val isChangingFinish: Boolean = false,
    val finishError: FinishError? = null,
    val removing: Possession? = null,
    val isRemoving: Boolean = false,
    val removeError: FinishError? = null
) {
    val isMutating: Boolean get() = isChangingFinish || isRemoving

    val canLoadMore: Boolean get() = hasMore && !isLoadingMore && !isLoading && !isMutating
}
