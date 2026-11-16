package ca.cstjean.pokeledger.ui.addcard

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityError

enum class AddStep { SEARCH, DETAILS }

/** Why the confirmation did not add anything. The user's input is kept in every case. */
sealed interface AddFailure {
    data object CardNotFound : AddFailure

    data object FinishNotAvailable : AddFailure

    data object Overflow : AddFailure

    data class Request(val failure: RequestFailure) : AddFailure
}

data class AddCardUiState(
    val step: AddStep = AddStep.SEARCH,
    val query: String = "",
    val cards: List<CatalogCard> = emptyList(),
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val searchFailure: RequestFailure? = null,
    val page: Int = 0,
    val hasMore: Boolean = false,
    val selected: CatalogCard? = null,
    val finish: Finish? = null,
    val quantityText: String = "1",
    val quantityError: QuantityError? = null,
    val isSubmitting: Boolean = false,
    val failure: AddFailure? = null,
    /** Set once the possession is added: the screen then hands over to the inventory. */
    val added: Possession? = null,
    /** The photo of the scan, when the flow comes from the scan: offered, never sent unless chosen. */
    val scanPhoto: PhotoUpload? = null,
    val useScanPhoto: Boolean = false,
    /** The card is added and its copy waits for the photo of the scan (sent, or failed). */
    val photoPendingFor: Possession? = null,
    val isSavingPhoto: Boolean = false,
    val photoError: PhotoError? = null
)
