package ca.cstjean.pokeledger.data.valuation

import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.data.common.coreV1Response
import ca.cstjean.pokeledger.data.common.requiredBody
import ca.cstjean.pokeledger.data.valuation.remote.ValuationApi
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.valuation.ValuationRepository
import ca.cstjean.pokeledger.domain.valuation.ValuationResult
import javax.inject.Inject

class ValuationRepositoryImpl @Inject constructor(
    private val api: ValuationApi,
    private val caller: ApiCaller
) : ValuationRepository {
    override suspend fun estimate(): ValuationResult = when (
        val outcome = caller.execute {
            coreV1Response { api.estimate().requiredBody().toDomain() }
        }
    ) {
        is ApiOutcome.Success -> ValuationResult.Success(outcome.body)
        is ApiOutcome.Rejected -> ValuationResult.Failed(RequestFailure.SERVER)
        is ApiOutcome.Failed -> ValuationResult.Failed(outcome.failure)
    }
}
