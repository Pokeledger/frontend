package ca.cstjean.pokeledger.data.valuation.mock

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.common.coreV1Response
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.readCorePagesConcurrent
import ca.cstjean.pokeledger.data.common.requiredBody
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import ca.cstjean.pokeledger.data.valuation.remote.CollectionValuationDto
import ca.cstjean.pokeledger.data.valuation.remote.ReferencePriceDto
import ca.cstjean.pokeledger.data.valuation.remote.ValuationApi
import ca.cstjean.pokeledger.data.valuation.remote.ValuedPossessionDto
import java.io.IOException
import java.math.BigDecimal
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import retrofit2.Response

/** Fictional prices over the current account's complete inventory, never written to its collection. */
class MockValuationApi(
    json: Json,
    private val server: MockServer,
    private val inventory: InventoryApi,
    private val scenario: String,
    private val now: () -> Instant = Instant::now
) : ValuationApi {
    private val responses = MockResponses(json)

    @Inject
    constructor(json: Json, server: MockServer, inventory: InventoryApi) :
        this(json, server, inventory, BuildConfig.VALUATION_SCENARIO)

    override suspend fun estimate(): Response<CollectionValuationDto> {
        val identity = server.currentIdentity()
        if (server.asUser(identity, persist = false) { true } != true) {
            return responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")
        }
        return scenarioFailure() ?: coreV1Response {
            val owned = if (scenario == "empty") {
                emptyList()
            } else {
                readCorePagesConcurrent(
                    isCurrent = { server.currentIdentity() == identity },
                    key = { it.id }
                ) { page ->
                    val result = inventory.listItems(page, PAGE_SIZE).requiredBody()
                    result.items to result.total
                }
            }
            val at = now().toString()
            val items = owned.map { it.valued(at) }
            val known = items.mapNotNull { item ->
                item.price?.amount?.toBigDecimal()?.multiply(item.quantity.toBigDecimal())
            }
            if (server.currentIdentity() != identity) throw CancellationException("Session changed")
            CollectionValuationDto(
                currency = "CAD",
                estimatedAt = at,
                total = known.takeIf { it.isNotEmpty() }?.fold(BigDecimal.ZERO, BigDecimal::add)
                    ?.toPlainString(),
                items = items
            )
        }
    }

    private fun scenarioFailure(): Response<CollectionValuationDto>? = when (scenario) {
        "offline" -> throw IOException("Simulated valuation network failure")
        "servererror" -> responses.error(MockResponses.HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")
        "refused" -> responses.error(HTTP_FORBIDDEN, "FORBIDDEN")
        "toomany" -> responses.error(MockResponses.HTTP_TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS")
        else -> null
    }

    private fun PossessionDto.valued(at: String): ValuedPossessionDto {
        val reason = when {
            scenario == "source-unavailable" -> "source_unavailable"
            scenario == "unknown" || card.isLocal || finish == "reverse" -> "unknown"
            else -> null
        }
        val price = if (reason == null) {
            ReferencePriceDto(
                amount = if (finish == "holo") "4.50" else "1.25",
                source = "PokeLedger demo",
                referencedAt = at
            )
        } else {
            null
        }
        return ValuedPossessionDto(
            id, card.id, card.name, card.setName, card.number, finish, quantity, price, reason
        )
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}
