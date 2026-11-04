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

    data class InvalidQuantity(val error: QuantityError) : ChangeFinishResult

    data class Failed(val failure: RequestFailure) : ChangeFinishResult
}

sealed interface RemoveResult {
    data object Success : RemoveResult

    data object NotFound : RemoveResult

    data class Failed(val failure: RequestFailure) : RemoveResult
}

interface InventoryRepository {
    suspend fun list(page: Int): InventoryResult

    /** Adds [quantity] copies: it accumulates on the existing possession of the same card and finish. */
    suspend fun add(cardId: String, finish: Finish, quantity: Int): AddResult

    suspend fun createLocalCard(draft: LocalCardDraft, verificationId: String): CreateCardResult

    suspend fun changeFinish(possessionId: String, finish: Finish): ChangeFinishResult

    /** Replaces the quantity before merging into an already owned target finish, if any. */
    suspend fun update(possessionId: String, finish: Finish, quantity: Int): ChangeFinishResult

    suspend fun remove(possessionId: String): RemoveResult
}
