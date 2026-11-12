package ca.cstjean.pokeledger.data.history

import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.data.history.remote.HistoryApi
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.history.HistoryOrder
import ca.cstjean.pokeledger.domain.history.HistoryQuery
import ca.cstjean.pokeledger.domain.history.HistoryRepository
import ca.cstjean.pokeledger.domain.history.HistoryResult
import javax.inject.Inject

/** Maps the history contract to domain results. Works the same with the real and the simulated API. */
class HistoryRepositoryImpl @Inject constructor(
    private val api: HistoryApi,
    private val caller: ApiCaller
) : HistoryRepository {
    override suspend fun events(cursor: String?, query: HistoryQuery): HistoryResult = when (
        val outcome = caller.execute {
            api.events(
                cursor = cursor,
                type = query.type?.apiValue,
                // The default order is not sent: the server answers newest first without it.
                order = query.order.takeIf { it != HistoryOrder.NEWEST_FIRST }?.apiValue
            )
        }
    ) {
        is ApiOutcome.Success -> HistoryResult.Success(outcome.body.toDomain())

        // A refused cursor is a server problem for the user; "Retry" starts again without it.
        is ApiOutcome.Rejected -> HistoryResult.Failed(RequestFailure.SERVER)

        is ApiOutcome.Failed -> HistoryResult.Failed(outcome.failure)
    }
}
