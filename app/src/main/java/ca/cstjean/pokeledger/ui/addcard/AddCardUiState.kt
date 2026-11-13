package ca.cstjean.pokeledger.ui.addcard

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityError

enum class AddStep { SEARCH, DETAILS, MANUAL }

/** Why the confirmation did not add anything. The user's input is kept in every case. */
sealed interface AddFailure {
    data object CardNotFound : AddFailure

    data object FinishNotAvailable : AddFailure

    data object Overflow : AddFailure

    data class Request(val failure: RequestFailure) : AddFailure
}

/** Outcome of the verification that is not a field error. */
enum class ManualNotice {
    /** The provider did not answer: never shown as "not listed". */
    UNAVAILABLE,
    SET_REQUIRED,
    VERIFICATION_EXPIRED
}

/** The card the user types when it is absent from the catalog. */
data class ManualUiState(
    val draft: LocalCardDraft = LocalCardDraft(),
    val usesRealLocalCards: Boolean = false,
    val sets: List<ca.cstjean.pokeledger.domain.catalog.CardSet> = emptyList(),
    val isLoadingSets: Boolean = false,
    val errors: Map<LocalCardField, LocalCardError> = emptyMap(),
    val isChecking: Boolean = false,
    /** Catalog cards found by the verification: the user should pick one of them. */
    val matches: List<CatalogCard> = emptyList(),
    val notice: ManualNotice? = null,
    val failure: RequestFailure? = null
)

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
    val manual: ManualUiState = ManualUiState(),
    /** The photo of the scan, when the flow comes from the scan: offered, never sent unless chosen. */
    val scanPhoto: PhotoUpload? = null,
    val useScanPhoto: Boolean = false,
    /** The card is added and its copy waits for the photo of the scan (sent, or failed). */
    val photoPendingFor: Possession? = null,
    val isSavingPhoto: Boolean = false,
    val photoError: PhotoError? = null
)
