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

sealed interface RemoveResult {
    data object Success : RemoveResult

    data object NotFound : RemoveResult

    data class Failed(val failure: RequestFailure) : RemoveResult
}

/**
 * How the inventory is ordered. [SET] (the default) groups the cards by extension, then by number; the others list
 * the cards one by one: by name, rarest first, or by copies owned, most first ([QUANTITY]) or fewest first
 * ([QUANTITY_ASC]). The possessions of a card stay together.
 */
enum class InventorySort(val apiValue: String) {
    SET("set"),
    NAME("name"),
    RARITY("rarity"),
    QUANTITY("quantity"),
    QUANTITY_ASC("quantity_asc")
}

/** Filters of the inventory (RM-INV-12) and its order; the empty filter lists everything. */
data class InventoryFilter(
    val name: String = "",
    val setId: String? = null,
    val rarity: String? = null,
    val finish: Finish? = null,
    /** The possessions of one card, in every finish (the card detail). */
    val cardId: String? = null,
    /** The order is not a filter: it never makes the list "filtered" (see [isEmpty]). */
    val sort: InventorySort = InventorySort.SET
) {
    val isEmpty: Boolean
        get() = name.isBlank() && setId == null && rarity == null && finish == null &&
            cardId == null

    companion object {
        /** `setId` of the cards that belong to no official extension (the personal cards). */
        const val PERSONAL_SET = "personal"
    }
}

interface InventoryRepository {
    suspend fun list(page: Int, filter: InventoryFilter = InventoryFilter()): InventoryResult

    /**
     * The extensions the account owns cards of, a page of extensions at a time, each with the first of its
     * cards (« Par extension »). The name, rarity and finish of [filter] narrow the cards; its extension and
     * order do not apply.
     */
    suspend fun sets(page: Int, filter: InventoryFilter = InventoryFilter()): ShelvesResult

    /** Adds [quantity] copies: it accumulates on the existing possession of the same card and finish. */
    suspend fun add(cardId: String, finish: Finish, quantity: Int): AddResult

    suspend fun createLocalCard(draft: LocalCardDraft, verificationId: String): CreateCardResult

    suspend fun changeFinish(possessionId: String, finish: Finish): ChangeFinishResult

    /** Replaces the source quantity before a possible merge into the target finish. */
    suspend fun update(possessionId: String, finish: Finish, quantity: Int): ChangeFinishResult

    suspend fun remove(possessionId: String): RemoveResult
}
