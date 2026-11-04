package ca.cstjean.pokeledger.data.catalog.mock

import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogPageDto
import ca.cstjean.pokeledger.data.catalog.remote.MatchRequestDto
import ca.cstjean.pokeledger.data.catalog.remote.VerifyRequestDto
import ca.cstjean.pokeledger.data.catalog.remote.VerifyResponseDto
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Simulated catalog, enabled by `pokeledger.mock.catalog=true` (debug builds only). It answers with the
 * DTOs of docs/api/inventory.md, so the real API is a drop-in replacement. Scenarios are chosen with
 * the values in [MockCatalogData]. Delete this package once the real service is deployed.
 */
class MockCatalogApi(private val json: Json, private val latencyMillis: Long) : CatalogApi {
    private val responses = MockResponses(json)

    @Inject
    constructor(json: Json) : this(json, DEFAULT_LATENCY_MILLIS)

    override suspend fun searchCards(
        query: String,
        page: Int,
        pageSize: Int
    ): Response<CatalogPageDto> {
        delay(latencyMillis)
        val word = query.trim().lowercase()
        failureFor<CatalogPageDto>(word)?.let { return it }
        val matches = ranked(word)
        val size = pageSize.coerceIn(1, MAX_PAGE_SIZE)
        val items = matches.drop((page - 1).coerceAtLeast(0) * size).take(size)
        return Response.success(CatalogPageDto(items, page, size, matches.size))
    }

    // Relevance: the name starts with the words, then a word of the name does, then the name
    // contains them (earlier first). Cards of equal relevance keep the catalog order.
    private fun ranked(word: String): List<CatalogCardDto> {
        fun rank(name: String): Int = when {
            name.startsWith(word) -> 0
            name.split(" ").any { it.startsWith(word) } -> 1
            else -> 2
        }
        return MockCatalogData.cards
            .filter { it.name.lowercase().contains(word) }
            .sortedWith(
                compareBy(
                    { rank(it.name.lowercase()) },
                    { it.name.lowercase().indexOf(word) }
                )
            )
    }

    /**
     * Candidates for a scan, best first: a Pokédex number match comes first (it is the priority key),
     * then the same collector number, then the closest name. A request without a usable key gets 400.
     */
    override suspend fun matchCards(
        body: MatchRequestDto,
        page: Int,
        pageSize: Int
    ): Response<CatalogPageDto> {
        delay(latencyMillis)
        val name = body.name?.trim().orEmpty().lowercase()
        return when {
            name.isEmpty() && body.pokedexNumber == null -> responses.invalid("name", "REQUIRED")

            else -> failureFor<CatalogPageDto>(name)
                ?: Response.success(matchPage(body, name, page, pageSize))
        }
    }

    private fun matchPage(
        body: MatchRequestDto,
        name: String,
        page: Int,
        pageSize: Int
    ): CatalogPageDto {
        val matches = MockCatalogData.cards
            .filter { isCandidate(it, name, body.pokedexNumber) }
            .sortedWith(
                compareBy(
                    {
                        if (body.pokedexNumber != null &&
                            it.pokedexNumber == body.pokedexNumber
                        ) {
                            0
                        } else {
                            1
                        }
                    },
                    { if (it.collectorNumber == body.collectorNumber) 0 else 1 },
                    { if (it.name.lowercase() == name) 0 else 1 },
                    { it.name.lowercase() }
                )
            )
        val size = pageSize.coerceIn(1, MAX_PAGE_SIZE)
        val items = matches.drop((page - 1).coerceAtLeast(0) * size).take(size)
        return CatalogPageDto(items, page, size, matches.size)
    }

    // The OCR name can carry extra words ("Pikachu ex") or miss some ("Charizard"): either contains the other.
    private fun isCandidate(card: CatalogCardDto, name: String, pokedexNumber: Int?): Boolean {
        val cardName = card.name.lowercase()
        val byName = name.isNotEmpty() && (cardName.contains(name) || name.contains(cardName))
        val byDex = pokedexNumber != null && card.pokedexNumber == pokedexNumber
        return byName || byDex
    }

    override suspend fun verify(body: VerifyRequestDto): Response<VerifyResponseDto> {
        delay(latencyMillis)
        val name = body.name.trim()
        return when {
            name.isEmpty() -> responses.invalid("name", "REQUIRED")

            name.length > NAME_MAX -> responses.invalid("name", "TOO_LONG")

            else -> failureFor<VerifyResponseDto>(name.lowercase())
                ?: Response.success(verdictFor(name))
        }
    }

    private fun verdictFor(name: String): VerifyResponseDto {
        val known = MockCatalogData.cards.filter { it.name.equals(name, ignoreCase = true) }
        return when {
            known.isNotEmpty() -> VerifyResponseDto("found", matches = known)

            name.equals(MockCatalogData.UNAVAILABLE_NAME, ignoreCase = true) ->
                VerifyResponseDto("unavailable")

            else -> VerifyResponseDto(
                "absent",
                verificationId = MockCatalogData.verificationIdFor(name)
            )
        }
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
        const val DEFAULT_LATENCY_MILLIS = 600L
        const val MAX_PAGE_SIZE = 50
        const val NAME_MAX = 100
    }
}
