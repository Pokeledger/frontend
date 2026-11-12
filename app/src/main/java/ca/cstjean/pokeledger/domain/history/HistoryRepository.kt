package ca.cstjean.pokeledger.domain.history

import ca.cstjean.pokeledger.domain.common.RequestFailure

sealed interface HistoryResult {
    data class Success(val page: HistoryPage) : HistoryResult

    data class Failed(val failure: RequestFailure) : HistoryResult
}

/** The history of the signed-in account (docs/api/history.md). Read only: nothing is ever restored. */
interface HistoryRepository {
    /**
     * The page after [cursor], or the first events of [query] when [cursor] is null. A cursor only goes with
     * the query it was given for.
     */
    suspend fun events(cursor: String? = null, query: HistoryQuery = HistoryQuery()): HistoryResult
}
