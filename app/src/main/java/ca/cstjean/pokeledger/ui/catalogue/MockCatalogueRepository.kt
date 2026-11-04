package ca.cstjean.pokeledger.ui.catalogue

import ca.cstjean.pokeledger.R
import kotlinx.coroutines.delay

enum class MockScenario(val labelRes: Int) {
    Success(R.string.mock_success),
    Empty(R.string.mock_empty),
    Error(R.string.mock_error),
    Offline(R.string.mock_offline),
    Forbidden(R.string.mock_forbidden),
    MissingData(R.string.mock_missing_data)
}

class MockCatalogueRepository(private val scenario: MockScenario = MockScenario.Success) :
    CatalogueRepository {
    private val failedRequests = mutableSetOf<String>()

    override suspend fun extensions(
        page: Int
    ): CatalogueResponse<CataloguePage<CatalogueExtension>> = if (page < 1) {
        CatalogueResponse.Failure(CatalogueError.InvalidRequest)
    } else {
        failure("extensions-$page") ?: CatalogueResponse.Success(paginate(MockExtensions, page))
    }

    override suspend fun extensionOptions(): CatalogueResponse<List<CatalogueExtension>> =
        failure("extension-options") ?: CatalogueResponse.Success(
            if (scenario ==
                MockScenario.Empty
            ) {
                emptyList()
            } else {
                MockExtensions.filter { it.supported }
            }
        )

    override suspend fun cards(
        extensionId: String,
        category: CardCategory?,
        page: Int
    ): CatalogueResponse<CataloguePage<CatalogueCard>> {
        val extension = MockExtensions.find { it.id == extensionId }
        return when {
            page < 1 || extension == null -> CatalogueResponse.Failure(
                CatalogueError.InvalidRequest
            )

            !extension.supported -> CatalogueResponse.Failure(CatalogueError.Forbidden)

            else -> failure("cards-$extensionId-$category-$page") ?: run {
                val cards = MockCards.filter {
                    it.extensionId == extensionId && (category == null || it.category == category)
                }
                CatalogueResponse.Success(paginate(cards.map(::withScenario), page))
            }
        }
    }

    override suspend fun card(id: String): CatalogueResponse<CatalogueCard> {
        val card = MockCards.find { it.id == id }
        return if (card == null) {
            CatalogueResponse.Failure(CatalogueError.InvalidRequest)
        } else {
            failure("card-$id") ?: CatalogueResponse.Success(withScenario(card))
        }
    }

    override suspend fun search(
        query: CatalogueSearchQuery,
        page: Int
    ): CatalogueResponse<CataloguePage<CatalogueCard>> {
        val extension = query.extensionId?.let { id -> MockExtensions.find { it.id == id } }
        return when {
            page < 1 || query.validate() != null ||
                (query.extensionId != null && extension == null) ->
                CatalogueResponse.Failure(CatalogueError.InvalidRequest)

            extension?.supported == false -> CatalogueResponse.Failure(CatalogueError.Forbidden)

            else -> failure("search-$query-$page") ?: CatalogueResponse.Success(
                paginate(
                    if (query.isBlank) {
                        emptyList()
                    } else {
                        MockCards.filter { it.matches(query) }.map(::withScenario)
                    },
                    page
                )
            )
        }
    }

    private suspend fun failure(key: String): CatalogueResponse.Failure? {
        delay(MOCK_DELAY_MILLIS)
        val error = when (scenario) {
            MockScenario.Error -> CatalogueError.Unavailable
            MockScenario.Offline -> CatalogueError.Offline
            MockScenario.Forbidden -> CatalogueError.Forbidden
            else -> null
        }
        return if (error != null &&
            failedRequests.add(key)
        ) {
            CatalogueResponse.Failure(error)
        } else {
            null
        }
    }

    private fun <T> paginate(items: List<T>, page: Int): CataloguePage<T> {
        // Drop avoids overflow from a caller-controlled page number.
        val offset = (page.toLong() - 1) * MOCK_PAGE_SIZE
        return if (scenario == MockScenario.Empty || offset >= items.size) {
            CataloguePage(emptyList(), null)
        } else {
            val result = items.drop(offset.toInt()).take(MOCK_PAGE_SIZE)
            CataloguePage(result, if (offset + result.size < items.size) page + 1 else null)
        }
    }

    private fun withScenario(card: CatalogueCard): CatalogueCard = if (scenario ==
        MockScenario.MissingData
    ) {
        card.copy(
            collectionNumber = null,
            rarity = null,
            finishes = emptySet(),
            mockArtworkRes = null
        )
    } else {
        card
    }
}

private fun CatalogueCard.matches(query: CatalogueSearchQuery): Boolean {
    val text = query.text.trim()
    val textMatches = text.isEmpty() || when (query.field) {
        CatalogueSearchField.Name -> name.orEmpty().contains(text, ignoreCase = true)
        CatalogueSearchField.PokedexNumber -> query.pokedexNumber in pokedexNumbers
        CatalogueSearchField.CollectionNumber -> sameCollectionNumber(text, collectionNumber)
    }
    return textMatches &&
        (query.extensionId == null || extensionId == query.extensionId) &&
        (query.category == null || category == query.category)
}

private const val MOCK_PAGE_SIZE = 3
private const val MOCK_DELAY_MILLIS = 350L

internal val MockExtensions = listOf(
    CatalogueExtension("151", "151"),
    CatalogueExtension("pre", "Prismatic Evolutions"),
    CatalogueExtension("promos", "Promos"),
    CatalogueExtension("unsupported", null, supported = false)
)

// Real national Pokédex numbers of the mock species.
private val MockPokedexNumbers = mapOf(
    "Eevee" to 133,
    "Vaporeon" to 134,
    "Jolteon" to 135,
    "Flareon" to 136,
    "Espeon" to 196,
    "Umbreon" to 197
)

// PDF names and numbers are preserved; all remaining fields are illustrative, not verified Cardex data.
internal val MockCards = listOf(
    CatalogueCard(
        "mock-151-133",
        "Eevee",
        "151",
        "151",
        "133/165",
        CardCategory.Pokemon,
        CardRarity.Uncommon,
        setOf(CardFinish.Normal, CardFinish.Reverse)
    ),
    CatalogueCard(
        "mock-151-134",
        "Vaporeon",
        "151",
        "151",
        "134/165",
        CardCategory.Pokemon,
        CardRarity.Rare,
        setOf(CardFinish.Holo, CardFinish.Reverse)
    ),
    CatalogueCard(
        "mock-151-135",
        "Jolteon",
        "151",
        "151",
        "135/165",
        CardCategory.Pokemon,
        CardRarity.Rare,
        setOf(CardFinish.Holo, CardFinish.Reverse)
    ),
    CatalogueCard(
        "mock-151-136",
        "Flareon",
        "151",
        "151",
        "136/165",
        CardCategory.Pokemon,
        CardRarity.Rare,
        setOf(CardFinish.Holo, CardFinish.Reverse)
    ),
    CatalogueCard(
        "mock-pre-034",
        "Espeon",
        "pre",
        "Prismatic Evolutions",
        "034",
        CardCategory.Pokemon,
        CardRarity.Rare,
        setOf(CardFinish.Holo)
    ),
    CatalogueCard(
        "mock-pre-060",
        "Umbreon",
        "pre",
        "Prismatic Evolutions",
        "060",
        CardCategory.Pokemon,
        CardRarity.Rare,
        setOf(CardFinish.Holo)
    ),
    CatalogueCard(
        "mock-151-159",
        "Energy Sticker",
        "151",
        "151",
        "159/165",
        CardCategory.Trainer,
        CardRarity.Uncommon,
        setOf(CardFinish.Normal, CardFinish.Reverse)
    ),
    CatalogueCard(
        "mock-151-energy",
        "Basic Psychic Energy",
        "151",
        "151",
        null,
        CardCategory.Energy,
        null,
        setOf(CardFinish.Normal)
    ),
    CatalogueCard(
        "mock-promo-eevee",
        "Eevee",
        "promos",
        "Promos",
        null,
        CardCategory.Promo,
        null,
        emptySet()
    )
).map {
    it.copy(
        pokedexNumbers = MockPokedexNumbers[it.name]?.let(::setOf).orEmpty(),
        mockArtworkRes = R.drawable.catalogue_mock_card
    )
}
