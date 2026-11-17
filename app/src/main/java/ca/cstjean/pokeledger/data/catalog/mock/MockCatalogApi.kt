package ca.cstjean.pokeledger.data.catalog.mock

import ca.cstjean.pokeledger.data.catalog.remote.CardSetDto
import ca.cstjean.pokeledger.data.catalog.remote.CardSetListDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogPageDto
import ca.cstjean.pokeledger.data.catalog.remote.MatchRequestDto
import ca.cstjean.pokeledger.data.catalog.remote.PokemonListDto
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.sameCollectorNumber
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Simulated catalog, enabled by `pokeledger.mock.catalog=true` (debug builds only). It answers with the
 * DTOs of docs/api/inventory.md on the paths of Core (`GET /cards`, `GET /cards/{cardId}`), so the real
 * API is a drop-in replacement. Scenarios are chosen with the values in [MockCatalogData]. Delete this
 * package once the real service is deployed.
 */
@Suppress("TooManyFunctions") // One simulated service: a function per route and per rule.
class MockCatalogApi(private val json: Json, private val latencyMillis: Long) : CatalogApi {
    private val responses = MockResponses(json)

    @Inject
    constructor(json: Json) : this(json, DEFAULT_LATENCY_MILLIS)

    override suspend fun cards(
        name: String?,
        setId: String?,
        rarity: String?,
        supertype: String?,
        number: String?,
        nationalPokedexNumber: Int?,
        finish: String?,
        page: Int,
        pageSize: Int,
        secret: Boolean?,
        type: String?,
        sort: String?
    ): Response<CatalogPageDto> {
        delay(latencyMillis)
        val word = name?.trim()?.lowercase().orEmpty()
        failureFor<CatalogPageDto>(word)?.let { return it }
        val set = setId?.let { id -> MockCatalogData.sets.firstOrNull { it.id == id } }
        return when {
            page < 1 -> responses.invalidQuery("page")

            pageSize < 1 || pageSize > MAX_PAGE_SIZE -> responses.invalidQuery("pageSize")

            word.length > NAME_MAX -> responses.invalidQuery("name")

            setId != null && set == null -> responses.invalidQuery("setId")

            set?.supported == false -> responses.error(HTTP_FORBIDDEN, "SET_NOT_SUPPORTED")

            sort != null && sort !in CARD_SORTS -> responses.invalidQuery("sort")

            else -> {
                val filter = Filter(setId, rarity, supertype, number, nationalPokedexNumber, finish)
                val kept = refined(ranked(word).filter(filter::matches), secret, type, sort)
                page(kept, page, pageSize)
            }
        }
    }

    // O1.3: secret flag, energy type (in `types`) and the name order.
    private fun refined(
        matches: List<CatalogCardDto>,
        secret: Boolean?,
        type: String?,
        sort: String?
    ): List<CatalogCardDto> {
        val kept = matches
            .filter { secret == null || it.isSecret == secret }
            .filter { card ->
                type == null || card.types.any { it.equals(type, ignoreCase = true) }
            }
        return if (sort ==
            "name_asc"
        ) {
            kept.sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
        } else {
            kept
        }
    }

    /** The filters of `GET /cards`, each compared like Core (exactly, without regard to case). */
    private data class Filter(
        val setId: String?,
        val rarity: String?,
        val supertype: String?,
        val number: String?,
        val pokedex: Int?,
        val finish: String?
    ) {
        fun matches(card: CatalogCardDto): Boolean = listOf(
            setId == null || card.setId == setId,
            rarity == null || card.rarity.equals(rarity, ignoreCase = true),
            supertype == null || sameCategory(card.supertype, supertype),
            number == null || sameCollectorNumber(number, card.number),
            pokedex == null || pokedex in card.nationalPokedexNumbers,
            finish == null || finish in card.availableFinishes
        ).all { it }
    }

    private fun page(
        matches: List<CatalogCardDto>,
        page: Int,
        pageSize: Int
    ): Response<CatalogPageDto> {
        val size = pageSize.coerceAtMost(MAX_PAGE_SIZE)
        val offset = (page.toLong() - 1) * size
        val items = if (offset >=
            matches.size
        ) {
            emptyList()
        } else {
            matches.drop(offset.toInt()).take(size)
        }
        return Response.success(CatalogPageDto(items, page, size, matches.size))
    }

    // Relevance: the name starts with the words, then a word of the name does, then the name contains
    // them (earlier first). Without words, the catalog order (set, then number). The scenario cards are
    // only found by their name.
    private fun ranked(word: String): List<CatalogCardDto> {
        if (word.isEmpty()) return MockCatalogData.cards.filter { !it.isScenario() }
        fun rank(name: String): Int = when {
            name.startsWith(word) -> 0
            name.split(" ").any { it.startsWith(word) } -> 1
            else -> 2
        }
        return MockCatalogData.cards
            .filter { it.name.lowercase().contains(word) }
            .sortedWith(
                compareBy({ rank(it.name.lowercase()) }, { it.name.lowercase().indexOf(word) })
            )
    }

    override suspend fun card(cardId: String): Response<CatalogCardDto> {
        delay(latencyMillis)
        return MockCatalogData.find(cardId)?.let { Response.success(it) }
            ?: responses.error(MockResponses.HTTP_NOT_FOUND, "CARD_NOT_FOUND")
    }

    // O1.1: unknown dates last, then name, then id; every known extension, even without cards.
    override suspend fun sets(name: String?, sort: String?): Response<CardSetListDto> {
        delay(latencyMillis)
        if (sort != null && sort !in SET_SORTS) {
            return responses.error(
                MockResponses.HTTP_BAD_REQUEST,
                "INVALID_QUERY",
                "sort" to "INVALID"
            )
        }
        val byName = compareBy<CardSetDto>({ it.name.lowercase() }, { it.id })
        val order = if (sort == "name_asc") {
            byName
        } else {
            compareBy<CardSetDto> { it.releaseDate == null }
                .thenByDescending { it.releaseDate }
                .then(byName)
        }
        val sets = MockCatalogData.sets
            .filter { name == null || it.name.contains(name.trim(), ignoreCase = true) }
            .sortedWith(order)
        return Response.success(CardSetListDto(sets))
    }

    override suspend fun pokemon(
        name: String?,
        nationalPokedexNumber: Int?
    ): Response<PokemonListDto> {
        delay(latencyMillis)
        val items = MockCatalogData.pokemon
            .filter { name == null || it.name.contains(name.trim(), ignoreCase = true) }
            .filter {
                nationalPokedexNumber == null ||
                    it.nationalPokedexNumber == nationalPokedexNumber
            }
        return Response.success(PokemonListDto(items))
    }

    /**
     * Candidates for a scan, best first: a Pokédex number match comes first (it is the priority key),
     * then the same collector number, then the closest name. Like Core, a request without criterion gets an
     * empty page and a collector number other than `number/total` gets 400.
     */
    override suspend fun matchCards(
        name: String?,
        collectorNumber: String?,
        pokedexNumber: Int?,
        page: Int,
        pageSize: Int
    ): Response<CatalogPageDto> {
        delay(latencyMillis)
        val body = MatchRequestDto(name, collectorNumber, pokedexNumber)
        val wanted = name?.trim().orEmpty().lowercase()
        return when {
            collectorNumber != null && !CORE_COLLECTOR_NUMBER.matches(collectorNumber) ->
                responses.invalidQuery("collectorNumber")

            pokedexNumber != null && pokedexNumber !in POKEDEX_NUMBERS ->
                responses.invalidQuery("pokedexNumber")

            page < 1 -> responses.invalidQuery("page")

            pageSize !in 1..MATCH_PAGE_SIZE -> responses.invalidQuery("pageSize")

            wanted.isEmpty() && collectorNumber == null && pokedexNumber == null ->
                Response.success(CatalogPageDto(emptyList(), page, pageSize, 0))

            else -> failureFor<CatalogPageDto>(wanted)
                ?: Response.success(matchPage(body, wanted, page, pageSize, MockCatalogData.cards))
        }
    }

    /** The matcher is still simulated, but its candidates must exist in the connected catalog. */
    fun matchFromCards(
        body: MatchRequestDto,
        page: Int,
        pageSize: Int,
        cards: List<CatalogCardDto>
    ): CatalogPageDto =
        matchPage(body, body.name.orEmpty().trim().lowercase(), page, pageSize, cards)

    private fun matchPage(
        body: MatchRequestDto,
        name: String,
        page: Int,
        pageSize: Int,
        cards: List<CatalogCardDto>
    ): CatalogPageDto {
        val matches = cards
            .filter {
                isCandidate(it, name, body.pokedexNumber) ||
                    sameNumber(body.collectorNumber, it.number)
            }
            .sortedWith(
                compareBy(
                    {
                        if (isCandidate(it, name, null) &&
                            exactNumber(body.collectorNumber, it)
                        ) {
                            0
                        } else {
                            1
                        }
                    },
                    { if (exactNumber(body.collectorNumber, it)) 0 else 1 },
                    {
                        if (isCandidate(it, name, null) &&
                            sameNumber(body.collectorNumber, it.number)
                        ) {
                            0
                        } else {
                            1
                        }
                    },
                    { if (body.pokedexNumber in it.nationalPokedexNumbers) 0 else 1 },
                    { if (it.name.lowercase() == name) 0 else 1 },
                    { it.name.lowercase() }
                )
            )
        // A3.5: ten candidates per page at most, then the next pages.
        val size = pageSize.coerceIn(1, MATCH_PAGE_SIZE)
        val skipped = (
            (page.toLong() - 1).coerceAtLeast(
                0L
            ) * size
            ).coerceAtMost(matches.size.toLong())
        val items = matches.drop(skipped.toInt()).take(size)
        return CatalogPageDto(items, page, size, matches.size)
    }

    // The OCR name can carry extra words ("Pikachu ex") or miss some ("Charizard"): either contains the other.
    private fun isCandidate(card: CatalogCardDto, name: String, pokedexNumber: Int?): Boolean {
        val cardName = card.name.lowercase()
        val byName = name.isNotEmpty() && (cardName.contains(name) || name.contains(cardName))
        val byDex = pokedexNumber != null && pokedexNumber in card.nationalPokedexNumbers
        return byName || byDex
    }

    private fun <T> failureFor(word: String): Response<T>? = when (word) {
        MockCatalogData.OFFLINE -> throw IOException("Simulated failure")

        MockCatalogData.SERVER_ERROR ->
            responses.error(MockResponses.HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")

        MockCatalogData.TOO_MANY_REQUESTS ->
            responses.error(MockResponses.HTTP_TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS")

        MockCatalogData.UNAUTHORIZED ->
            responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")

        else -> null
    }

    private companion object {
        const val DEFAULT_LATENCY_MILLIS = 450L

        // C0: pageSize at most 100.
        const val MAX_PAGE_SIZE = 100
        const val MATCH_PAGE_SIZE = 10

        // Same checks as `GET /catalog/cards/match` on Core.
        val CORE_COLLECTOR_NUMBER = Regex("""\d+/\d+""")
        val POKEDEX_NUMBERS = 1..1500
        val CARD_SORTS = setOf("relevance", "name_asc")
        val SET_SORTS = setOf("release_date_desc", "name_asc")
        const val NAME_MAX = 100
        const val HTTP_FORBIDDEN = 403
        const val HTTP_CREATED = 201

        fun CatalogCardDto.isScenario() = setId == MockCatalogData.SET_SCENARIOS

        fun exactNumber(wanted: String?, card: CatalogCardDto): Boolean {
            if (!sameNumber(wanted, card.number)) return false
            val total = wanted?.substringAfter('/', "")?.trim()?.trimStart('0')
            val printed = card.number?.substringAfter('/', "")?.ifBlank { null }
                ?: card.printedTotal?.toString()
            return total.isNullOrEmpty() || total.equals(printed?.trimStart('0'), ignoreCase = true)
        }

        fun sameNumber(wanted: String?, number: String?) =
            wanted != null && sameCollectorNumber(wanted, number)

        fun sameCategory(a: String?, b: String) =
            CardCategory.fromApi(a) != null && CardCategory.fromApi(a) == CardCategory.fromApi(b)
    }
}
