package ca.cstjean.pokeledger.ui.catalogue

import androidx.annotation.DrawableRes
import ca.cstjean.pokeledger.R

enum class CardCategory(val labelRes: Int) {
    Pokemon(R.string.category_pokemon),
    Trainer(R.string.category_trainer),
    Energy(R.string.category_energy),
    Promo(R.string.category_promo)
}

enum class CardRarity(val labelRes: Int) {
    Uncommon(R.string.rarity_uncommon),
    Rare(R.string.rarity_rare)
}

enum class CardFinish(val labelRes: Int) {
    Normal(R.string.finish_normal),
    Holo(R.string.finish_holo),
    Reverse(R.string.finish_reverse)
}

data class CatalogueExtension(val id: String, val name: String?, val supported: Boolean = true)

data class CatalogueCard(
    val id: String,
    val name: String?,
    val extensionId: String,
    val extensionName: String?,
    val collectionNumber: String?,
    val category: CardCategory,
    val rarity: CardRarity?,
    val finishes: Set<CardFinish>,
    // National Pokédex numbers of the species on the card; empty for Trainer and Energy cards.
    val pokedexNumbers: Set<Int> = emptySet(),
    val imageUrl: String? = null,
    @DrawableRes val mockArtworkRes: Int? = null
)

data class CataloguePage<T>(val items: List<T>, val nextPage: Int?)

enum class CatalogueError(val labelRes: Int) {
    Offline(R.string.catalogue_offline),
    Unavailable(R.string.catalogue_error),
    Forbidden(R.string.catalogue_forbidden),
    InvalidRequest(R.string.catalogue_invalid_request),
    InvalidResponse(R.string.catalogue_invalid_response)
}

sealed interface CatalogueResponse<out T> {
    data class Success<T>(val value: T) : CatalogueResponse<T>

    data class Failure(val error: CatalogueError) : CatalogueResponse<Nothing>
}

/**
 * Frontend contract shared by the mock and the future PokeLedger backend adapter.
 * Pages start at 1; null nextPage is terminal. No direct Cardex calls.
 */
interface CatalogueRepository {
    suspend fun extensions(page: Int): CatalogueResponse<CataloguePage<CatalogueExtension>>

    /** Complete supported expansion list for search filters, independent of browsing pagination. */
    suspend fun extensionOptions(): CatalogueResponse<List<CatalogueExtension>>

    suspend fun cards(
        extensionId: String,
        category: CardCategory?,
        page: Int
    ): CatalogueResponse<CataloguePage<CatalogueCard>>

    suspend fun card(id: String): CatalogueResponse<CatalogueCard>

    /** Searches the whole catalogue (P2A26E1-16); an invalid query fails with InvalidRequest. */
    suspend fun search(
        query: CatalogueSearchQuery,
        page: Int
    ): CatalogueResponse<CataloguePage<CatalogueCard>>
}

fun filterCatalogue(
    cards: List<CatalogueCard>,
    query: String,
    rarity: CardRarity?,
    finish: CardFinish?
): List<CatalogueCard> = cards.filter { card ->
    card.name.orEmpty().contains(query.trim(), ignoreCase = true) &&
        (rarity == null || card.rarity == rarity) &&
        (finish == null || finish in card.finishes)
}

internal fun <T> CataloguePage<T>.isValid(
    requestedPage: Int,
    previousIds: List<String>,
    id: (T) -> String
): Boolean {
    val ids = items.map(id)
    return requestedPage > 0 &&
        (nextPage == null || (nextPage > requestedPage && items.isNotEmpty())) &&
        ids.all { it.isNotBlank() && it !in previousIds } &&
        ids.distinct().size == ids.size
}
