package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.catalog.remote.CardCriteriaDto
import ca.cstjean.pokeledger.data.catalog.remote.CardVerificationDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogPageDto
import ca.cstjean.pokeledger.data.catalog.remote.MatchRequestDto
import ca.cstjean.pokeledger.data.catalog.remote.VerificationVerdictDto
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CardResult
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.MatchQuery
import ca.cstjean.pokeledger.domain.catalog.PokemonResult
import ca.cstjean.pokeledger.domain.catalog.PokemonSpecies
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.catalog.SetSort
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.catalog.VerifyResult
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import javax.inject.Inject

/** Maps the catalog contract to domain results. Works the same with the real and the simulated API. */
class CatalogRepositoryImpl @Inject constructor(
    private val api: CatalogApi,
    private val caller: ApiCaller
) : CatalogRepository {

    override suspend fun browse(query: CardQuery, page: Int): SearchResult {
        val text = query.trimmed.ifEmpty { null }
        // Two different Pokédex numbers (the filter and the search) match nothing: no request is needed.
        if (query.isContradictory) return SearchResult.Success(PagedResult(emptyList(), page, 0))
        return toSearchResult(
            caller.execute {
                api.cards(
                    name = text.takeIf { query.field == SearchField.NAME },
                    setId = query.setId,
                    rarity = query.rarity.takeUnless { it == CardQuery.SECRET },
                    supertype = query.category?.apiValue,
                    number = text.takeIf { query.field == SearchField.COLLECTOR_NUMBER },
                    nationalPokedexNumber = query.pokedexFilter,
                    finish = query.finish?.apiValue,
                    page = page,
                    pageSize = PagedResult.PAGE_SIZE,
                    // « Secrètes » is every secret card (secret=true), not one provider rarity (PO).
                    secret = true.takeIf { query.rarity == CardQuery.SECRET }
                )
            }
        )
    }

    override suspend fun match(query: MatchQuery, page: Int): SearchResult {
        val request = MatchRequestDto(
            name = query.name?.trim()?.ifEmpty { null },
            collectorNumber = query.collectorNumber?.trim()?.ifEmpty { null },
            pokedexNumber = query.pokedexNumber
        )
        // The service needs a name or a Pokédex number (RM-SCN): without either there is nothing to
        // match, which is no correspondence, not a server error.
        if (request.name == null && request.pokedexNumber == null) {
            return SearchResult.Success(PagedResult(emptyList(), page, 0))
        }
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

    override suspend fun card(id: String): CardResult =
        when (val outcome = caller.execute { api.card(id) }) {
            is ApiOutcome.Success -> CardResult.Success(outcome.body.toDomain())

            is ApiOutcome.Rejected ->
                if (outcome.error.code == CODE_CARD_NOT_FOUND) {
                    CardResult.NotFound
                } else {
                    CardResult.Failed(RequestFailure.SERVER)
                }

            is ApiOutcome.Failed -> CardResult.Failed(outcome.failure)
        }

    override suspend fun sets(): SetsResult = sets(SetSort.RECENT)

    override suspend fun sets(sort: SetSort): SetsResult = when (
        val outcome = caller.execute { api.sets(sort = sort.apiValue) }
    ) {
        is ApiOutcome.Success -> SetsResult.Success(outcome.body.items.map { it.toDomain() })
        is ApiOutcome.Rejected -> SetsResult.Failed(RequestFailure.SERVER)
        is ApiOutcome.Failed -> SetsResult.Failed(outcome.failure)
    }

    // Sorted by Pokédex number, each number once: the filter lists them in the order of the Pokédex.
    override suspend fun pokemon(): PokemonResult =
        when (val outcome = caller.execute { api.pokemon() }) {
            is ApiOutcome.Success -> PokemonResult.Success(
                outcome.body.items
                    .filter { it.nationalPokedexNumber > 0 && it.name.isNotBlank() }
                    .distinctBy { it.nationalPokedexNumber }
                    .sortedBy { it.nationalPokedexNumber }
                    .map { PokemonSpecies(it.nationalPokedexNumber, it.name.trim()) }
            )

            is ApiOutcome.Rejected -> PokemonResult.Failed(RequestFailure.SERVER)

            is ApiOutcome.Failed -> PokemonResult.Failed(outcome.failure)
        }

    override suspend fun verify(draft: LocalCardDraft): VerifyResult {
        // A3.8: the extension and the printed number are required by Core; the screen asks for them first.
        val request = CardVerificationDto(
            type = "card",
            criteria = CardCriteriaDto(
                setId = draft.verificationSetId.trim(),
                name = draft.name.trim(),
                number = draft.collectorNumber.trim()
            )
        )
        return when (val outcome = caller.execute { api.verify(request) }) {
            is ApiOutcome.Success -> outcome.body.toResult()
            is ApiOutcome.Rejected -> VerifyResult.Rejected(outcome.error.localCardErrors())
            is ApiOutcome.Failed -> VerifyResult.Failed(outcome.failure)
        }
    }

    // "found" gives the id of the card to read again; an id that cannot be read, or an unknown verdict, is a
    // server problem: it must never turn into "not listed".
    private suspend fun VerificationVerdictDto.toResult(): VerifyResult = when (status) {
        "found" -> id?.let { found ->
            when (val card = card(found)) {
                is CardResult.Success -> VerifyResult.Found(listOf(card.card))
                is CardResult.Failed -> VerifyResult.Failed(card.failure)
                CardResult.NotFound -> VerifyResult.Failed(RequestFailure.SERVER)
            }
        } ?: VerifyResult.Failed(RequestFailure.SERVER)

        "absent" -> VerifyResult.Absent

        "unavailable" -> VerifyResult.Unavailable

        else -> VerifyResult.Failed(RequestFailure.SERVER)
    }

    private companion object {
        const val CODE_CARD_NOT_FOUND = "CARD_NOT_FOUND"
    }
}
