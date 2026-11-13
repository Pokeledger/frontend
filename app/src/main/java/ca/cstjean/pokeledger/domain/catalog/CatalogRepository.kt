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

/**
 * What was read on a physical card, sent to the match service (P2A26E1-19). Any field can be missing:
 * the national Pokédex number is not printed on every card, and the name can be unreadable.
 */
data class MatchQuery(
    val name: String? = null,
    /** Number printed in the set, such as `133/165`. Not the Pokédex number. */
    val collectorNumber: String? = null,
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

    suspend fun verify(draft: LocalCardDraft): VerifyResult

    /**
     * Candidate cards for what was read on a physical card, best first, page [page] starting at 1.
     * Matching never adds a possession (RM-SCN-08): the user still confirms a card, finish and quantity.
     */
    suspend fun match(query: MatchQuery, page: Int): SearchResult
}
