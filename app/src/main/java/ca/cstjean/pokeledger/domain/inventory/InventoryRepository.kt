package ca.cstjean.pokeledger.domain.inventory

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure

sealed interface InventoryResult {
    data class Success(val possessions: PagedResult<Possession>) : InventoryResult

    data class Failed(val failure: RequestFailure) : InventoryResult
}

sealed interface AddResult {
    /** [possession] holds the total after the addition. */
    data class Success(val possession: Possession) : AddResult

    data class InvalidQuantity(val error: QuantityError) : AddResult

    data object FinishNotAvailable : AddResult

    data object CardNotFound : AddResult

    data object QuantityOverflow : AddResult

    data class Failed(val failure: RequestFailure) : AddResult
}

sealed interface CreateCardResult {
    data class Created(val card: CatalogCard) : CreateCardResult

    data class Rejected(val errors: Map<LocalCardField, LocalCardError>) : CreateCardResult

    /** The "absent" verdict is missing or too old: the card has to be verified again. */
    data object VerificationRequired : CreateCardResult

    data class Failed(val failure: RequestFailure) : CreateCardResult
}

sealed interface ChangeFinishResult {
    /** [possession] is the result, merged with an existing one when the target finish was owned. */
    data class Success(val possession: Possession) : ChangeFinishResult

    data object FinishNotAvailable : ChangeFinishResult

    data object NotFound : ChangeFinishResult

    /** Merging into the possession of the target finish would exceed the largest quantity. */
    data object QuantityOverflow : ChangeFinishResult

    data class Failed(val failure: RequestFailure) : ChangeFinishResult
}

sealed interface RemoveItemResult {
    /** The possession is gone, and with it its places in binders (RM-INV-09). */
    data object Removed : RemoveItemResult

    /** Already gone: the screen reads the possessions again. */
    data object NotFound : RemoveItemResult

    data class Failed(val failure: RequestFailure) : RemoveItemResult
}

/** Filters of the inventory (RM-INV-12); the empty filter lists everything. */
data class InventoryFilter(
    val name: String = "",
    val setId: String? = null,
    val rarity: String? = null,
    val finish: Finish? = null,
    /** The possessions of one card, in every finish (the card detail). */
    val cardId: String? = null
) {
    val isEmpty: Boolean
        get() = name.isBlank() && setId == null && rarity == null && finish == null &&
            cardId == null
}

interface InventoryRepository {
    suspend fun list(page: Int, filter: InventoryFilter = InventoryFilter()): InventoryResult

    /** Adds [quantity] copies: it accumulates on the existing possession of the same card and finish. */
    suspend fun add(cardId: String, finish: Finish, quantity: Int): AddResult

    suspend fun createLocalCard(draft: LocalCardDraft, verificationId: String): CreateCardResult

    suspend fun changeFinish(possessionId: String, finish: Finish): ChangeFinishResult

    /**
     * Removes a possession whole (RM-INV-09): its places in binders go with it; the card stays in the
     * catalog and the goals and wishlist are not touched.
     */
    suspend fun remove(possessionId: String): RemoveItemResult
}
