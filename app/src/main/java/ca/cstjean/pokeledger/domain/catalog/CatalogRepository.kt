package ca.cstjean.pokeledger.domain.catalog

import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure

sealed interface SearchResult {
    data class Success(val cards: PagedResult<CatalogCard>) : SearchResult

    data class Failed(val failure: RequestFailure) : SearchResult
}

sealed interface CardResult {
    data class Success(val card: CatalogCard) : CardResult

    data object NotFound : CardResult

    data class Failed(val failure: RequestFailure) : CardResult
}

sealed interface SetsResult {
    data class Success(val sets: List<CardSet>) : SetsResult

    data class Failed(val failure: RequestFailure) : SetsResult
}

/**
 * What was read on a physical card, sent to the match service (P2A26E1-19). Any field can be missing:
 * the scan uses only the name and printed collector number; either may be unreadable.
 */
data class MatchQuery(
    val name: String? = null,
    /** Number printed in the set, such as `133/165`. Not the Pokédex number. */
    val collectorNumber: String? = null,
    /** Legacy compatibility field, never extracted by the Android scanner. */
    val pokedexNumber: Int? = null
)

interface CatalogRepository {
    /** Cards matching [query] (the whole catalog when it is blank), page [page] starting at 1. */
    suspend fun browse(query: CardQuery, page: Int): SearchResult

    /** Cards whose name contains [name] (all cards when blank). */
    suspend fun search(name: String, page: Int): SearchResult = browse(CardQuery(text = name), page)

    suspend fun card(id: String): CardResult

    /** Every extension of the catalog, for the filters and the set goals. */
    suspend fun sets(): SetsResult

    /** The extensions in the order [sort] (O1.1); fakes may ignore the order. */
    suspend fun sets(sort: SetSort): SetsResult = sets()

    /** Every Pokémon the catalog has cards of, by national Pokédex number (the Pokémon filter). */
    suspend fun pokemon(): PokemonResult

    /**
     * Candidate cards for what was read on a physical card, best first, page [page] starting at 1.
     * Matching never adds a possession (RM-SCN-08): the user still confirms a card, finish and quantity.
     */
    suspend fun match(query: MatchQuery, page: Int): SearchResult
}
