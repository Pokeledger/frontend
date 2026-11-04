package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogPageDto
import ca.cstjean.pokeledger.data.catalog.remote.MatchRequestDto
import ca.cstjean.pokeledger.data.catalog.remote.VerifyRequestDto
import ca.cstjean.pokeledger.data.catalog.remote.VerifyResponseDto
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.MatchQuery
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.catalog.VerifyResult
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import javax.inject.Inject

/** Maps the catalog contract to domain results. Works the same with the real and the simulated API. */
class CatalogRepositoryImpl @Inject constructor(
    private val api: CatalogApi,
    private val caller: ApiCaller
) : CatalogRepository {

    override suspend fun search(query: String, page: Int): SearchResult = toSearchResult(
        caller.execute {
            api.searchCards(query.trim(), page, PagedResult.PAGE_SIZE)
        }
    )

    override suspend fun match(query: MatchQuery, page: Int): SearchResult {
        val request = MatchRequestDto(
            name = query.name?.trim()?.ifEmpty { null },
            collectorNumber = query.collectorNumber?.trim()?.ifEmpty { null },
            pokedexNumber = query.pokedexNumber
        )
        return toSearchResult(
            caller.execute {
                api.matchCards(request, page, PagedResult.PAGE_SIZE)
            }
        )
    }

    private fun toSearchResult(outcome: ApiOutcome<CatalogPageDto>): SearchResult = when (outcome) {
        is ApiOutcome.Success -> SearchResult.Success(
            PagedResult(
                items = outcome.body.items.map { it.toDomain() },
                page = outcome.body.page,
                total = outcome.body.total
            )
        )

        is ApiOutcome.Rejected -> SearchResult.Failed(RequestFailure.SERVER)

        is ApiOutcome.Failed -> SearchResult.Failed(outcome.failure)
    }

    override suspend fun verify(draft: LocalCardDraft): VerifyResult {
        val request = VerifyRequestDto(
            name = draft.name.trim(),
            collectorNumber = draft.collectorNumber.trim().ifEmpty { null }
        )
        return when (val outcome = caller.execute { api.verify(request) }) {
            is ApiOutcome.Success -> outcome.body.toResult()
            is ApiOutcome.Rejected -> VerifyResult.Rejected(outcome.error.localCardErrors())
            is ApiOutcome.Failed -> VerifyResult.Failed(outcome.failure)
        }
    }

    // An "absent" verdict without a verification id, or an unknown verdict, is a server problem:
    // it must never turn into "not listed".
    private fun VerifyResponseDto.toResult(): VerifyResult = when (verdict) {
        "found" -> VerifyResult.Found(matches.map { it.toDomain() })

        "absent" ->
            verificationId?.let { VerifyResult.Absent(it) }
                ?: VerifyResult.Failed(RequestFailure.SERVER)

        "unavailable" -> VerifyResult.Unavailable

        else -> VerifyResult.Failed(RequestFailure.SERVER)
    }
}
