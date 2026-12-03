package ca.cstjean.pokeledger.domain.binders

import ca.cstjean.pokeledger.domain.common.RequestFailure

sealed interface BindersResult {
    data class Success(val binders: List<BinderSummary>) : BindersResult

    data class Failed(val failure: RequestFailure) : BindersResult
}

sealed interface BinderResult {
    data class Success(val binder: Binder) : BinderResult

    data object NotFound : BinderResult

    data class Failed(val failure: RequestFailure) : BinderResult
}

sealed interface SaveBinderResult {
    data class Saved(val binder: BinderSummary) : SaveBinderResult

    data class Rejected(val error: BinderNameError) : SaveBinderResult

    /** The binder to rename does not exist (any more) for this account. */
    data object NotFound : SaveBinderResult

    /** `409 REVISION_CONFLICT`: changed meanwhile (another phone); read it again. */
    data object Conflict : SaveBinderResult

    data class Failed(val failure: RequestFailure) : SaveBinderResult
}

sealed interface DeleteBinderResult {
    data object Deleted : DeleteBinderResult

    /** Already gone: the screen reads the list again. */
    data object NotFound : DeleteBinderResult

    data class Failed(val failure: RequestFailure) : DeleteBinderResult
}

sealed interface AddToBinderResult {
    data object Added : AddToBinderResult

    /**
     * The card is already in this binder, in this finish or another (`409 CARD_ALREADY_IN_BINDER`):
     * refused, nothing changed.
     */
    data object AlreadyIn : AddToBinderResult

    /** The possession is not (any more) one of this account's: nothing changed. */
    data object PossessionNotFound : AddToBinderResult

    data object BinderNotFound : AddToBinderResult

    data class Failed(val failure: RequestFailure) : AddToBinderResult
}

sealed interface RemoveFromBinderResult {
    data object Removed : RemoveFromBinderResult

    /** Already out of the binder: the screen reads it again. */
    data object NotFound : RemoveFromBinderResult

    /** `409 REVISION_CONFLICT`: the binder changed meanwhile; read it again. */
    data object Conflict : RemoveFromBinderResult

    data class Failed(val failure: RequestFailure) : RemoveFromBinderResult
}

sealed interface ReorderResult {
    /** [binder] is the binder in its personal order, as the server saved it. */
    data class Saved(val binder: Binder) : ReorderResult

    /** The binder no longer holds exactly these cards (changed elsewhere): it has to be read again. */
    data object OutOfDate : ReorderResult

    data object PartiallySaved : ReorderResult

    data object NotFound : ReorderResult

    data class Failed(val failure: RequestFailure) : ReorderResult
}

/** The binders of the signed-in account (EF06, RM-BND). The server owns the data; nothing is kept here. */
interface BinderRepository {
    /**
     * The binders, by name. With [cardId], each tells which possessions of that card it holds (`possessionIds`),
     * for the picker of the card detail. With [name], only the binders whose name contains it (a search).
     */
    suspend fun list(cardId: String? = null, name: String? = null): BindersResult

    /** Binder [id] with its cards in the order of [sort]; the personal order is not changed by a sort. */
    suspend fun get(id: String, sort: BinderSort = BinderSort.CUSTOM): BinderResult

    /** [color] is one of [BinderColors] or null (default). */
    suspend fun create(name: String, color: String? = null): SaveBinderResult

    /** Name and colour of [binder], with the revision it was read at. */
    suspend fun update(binder: BinderSummary, name: String, color: String?): SaveBinderResult

    /** Deletes the binder only: the possessions stay in the inventory (RM-BND-02). */
    suspend fun delete(id: String): DeleteBinderResult

    /**
     * Places a possession in a binder (one per card, whatever the finish); its quantity is not touched
     * (RM-BND-03). [revision] is the binder's as read: Core v0.3.3 (P2A26E1-216) no longer compares it, so an
     * add made from another phone meanwhile never refuses this one; both cards are kept. Read the binder again.
     */
    suspend fun add(binderId: String, possessionId: String, revision: Int): AddToBinderResult

    /** Takes the possession out of the binder (by possession id); it stays in the inventory. */
    suspend fun remove(
        binderId: String,
        possessionId: String,
        revision: Int
    ): RemoveFromBinderResult

    /** Saves the personal order: [entryIds] holds every entry of the binder, in the new order (RM-BND-05). */
    suspend fun reorder(binderId: String, entryIds: List<String>, revision: Int): ReorderResult
}
