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

/**
 * One extension of the « Par extension » view: a row with the first cards the account owns of it ([cards]),
 * out of [cardCount]. The view lists extensions, not cards, so reaching an extension never means loading the
 * cards of the ones before it. [key] is the extension id, or [InventoryFilter.PERSONAL_SET] for the personal
 * cards, which belong to none; [setName] is null for those.
 */
data class SetShelf(
    val key: String,
    val setName: String?,
    val cardCount: Int,
    val cards: List<OwnedCard>
) {
    /** More cards than the row shows: the extension screen has them all. */
    val hasMore: Boolean get() = cardCount > cards.size
}

sealed interface ShelvesResult {
    data class Success(val shelves: PagedResult<SetShelf>) : ShelvesResult

    data class Failed(val failure: RequestFailure) : ShelvesResult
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

/** Totals of the possessions matching a filter, counted by the server (Q7, Q29). */
data class CollectionSummary(
    /** Copies, every finish. */
    val copies: Long,
    /** Different cards, a card owned in two finishes counting once. */
    val distinctCards: Int,
    /** Extra copies: the sum of max(quantity - 1, 0) per card and finish. */
    val duplicates: Long
)

sealed interface SummaryResult {
    data class Success(val summary: CollectionSummary) : SummaryResult

    data class Failed(val failure: RequestFailure) : SummaryResult
}

sealed interface RemoveResult {
    data object Success : RemoveResult

    data object NotFound : RemoveResult

    data class Failed(val failure: RequestFailure) : RemoveResult
}

interface InventoryRepository {
    /** Released Core creates a local card and its possession together, only at confirmation. */
    val preparesLocalCards: Boolean get() = true

    suspend fun addLocal(draft: LocalCardDraft, finish: Finish, quantity: Int): AddResult =
        AddResult.Failed(RequestFailure.SERVER)

    /**
     * One page of [pageSize] possessions (50 at most). [PagedResult.hasMore] counts pages of
     * [PagedResult.PAGE_SIZE]: with another size, compare the items read with the total.
     */
    suspend fun list(
        page: Int,
        filter: InventoryFilter = InventoryFilter(),
        pageSize: Int = PagedResult.PAGE_SIZE
    ): InventoryResult

    /** Totals of the possessions matching [filter] (its order is ignored). */
    suspend fun summary(filter: InventoryFilter = InventoryFilter()): SummaryResult

    /**
     * The extensions the account owns cards of, a page of extensions at a time, each with the first of its
     * cards (« Par extension »). The search (name or Pokédex number), rarity, finish and quantity of [filter]
     * narrow the cards; its extension and order do not apply.
     */
    suspend fun sets(page: Int, filter: InventoryFilter = InventoryFilter()): ShelvesResult

    /** Adds [quantity] copies: it accumulates on the existing possession of the same card and finish. */
    suspend fun add(cardId: String, finish: Finish, quantity: Int): AddResult

    /** The personal card shown until the confirmation; nothing is created before [addLocal] (A3.7). */
    suspend fun createLocalCard(draft: LocalCardDraft): CreateCardResult

    suspend fun changeFinish(possessionId: String, finish: Finish): ChangeFinishResult

    /** Replaces the source quantity before a possible merge into the target finish. */
    suspend fun update(possessionId: String, finish: Finish, quantity: Int): ChangeFinishResult

    suspend fun remove(possessionId: String): RemoveResult
}
