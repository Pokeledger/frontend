package ca.cstjean.pokeledger.domain.catalog

import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure

sealed interface SearchResult {
    data class Success(val cards: PagedResult<CatalogCard>) : SearchResult

    data class Failed(val failure: RequestFailure) : SearchResult
}

/** Answer of the catalog verification (RM-CAT-14). */
sealed interface VerifyResult {
    /** The provider knows the card: the user should pick it instead of creating one. */
    data class Found(val cards: List<CatalogCard>) : VerifyResult

    /** The provider answered and does not know the card; [verificationId] allows creating it. */
    data class Absent(val verificationId: String) : VerifyResult

    /** The provider did not answer. Never the same as "not listed". */
    data object Unavailable : VerifyResult

    data class Rejected(val errors: Map<LocalCardField, LocalCardError>) : VerifyResult

    data class Failed(val failure: RequestFailure) : VerifyResult
}

interface CatalogRepository {
    /** Cards whose name contains [query] (all cards when blank), page [page] starting at 1. */
    suspend fun search(query: String, page: Int): SearchResult

    suspend fun verify(draft: LocalCardDraft): VerifyResult
}
