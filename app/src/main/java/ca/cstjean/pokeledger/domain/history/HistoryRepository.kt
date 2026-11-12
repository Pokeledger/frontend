package ca.cstjean.pokeledger.domain.history

import ca.cstjean.pokeledger.domain.common.RequestFailure

sealed interface HistoryResult {
    data class Success(val page: HistoryPage) : HistoryResult

    data class Failed(val failure: RequestFailure) : HistoryResult
}

/** The history of the signed-in account (docs/api/history.md). Read only: nothing is ever restored. */
interface HistoryRepository {
    /** The page after [cursor], or the newest events when [cursor] is null. */
    suspend fun events(cursor: String? = null): HistoryResult
}
