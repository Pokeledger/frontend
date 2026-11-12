package ca.cstjean.pokeledger.data.history.mock

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockUserData
import ca.cstjean.pokeledger.data.common.mock.StoredHistoryEvent
import ca.cstjean.pokeledger.data.history.IMPORT_TYPE
import ca.cstjean.pokeledger.data.history.remote.HistoryApi
import ca.cstjean.pokeledger.data.history.remote.HistoryCardDto
import ca.cstjean.pokeledger.data.history.remote.HistoryEventDto
import ca.cstjean.pokeledger.data.history.remote.HistoryPageDto
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi.Companion.cardOf
import java.io.IOException
import java.time.Instant
import java.util.Base64
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Simulated history, enabled by `pokeledger.mock.history=true` (debug builds only). The events belong to the
 * signed-in account and are kept by [MockServer]; the simulated inventory writes one for each validated
 * addition, removal or correction, in the same step as the change (RM-HIS-01, RM-HIS-03), and a refused
 * request writes none. It applies docs/api/history.md: newest first, ties broken by the identifier, paging
 * by an opaque cursor so that events arriving meanwhile never repeat a line (RM-HIS-05), no session answers
 * `401`. An account without events (the admin) shows the empty history. The accounts of [MockHistoryScenarios]
 * make it fail (`offline`, `servererror`, `toomany`). Delete this package once the real service is deployed.
 */
class MockHistoryApi(json: Json, private val server: MockServer, private val latencyMillis: Long) :
    HistoryApi {
    private val responses = MockResponses(json)

    @Inject
    constructor(json: Json, server: MockServer) : this(json, server, DEFAULT_LATENCY_MILLIS)

    override suspend fun events(cursor: String?, limit: Int?): Response<HistoryPageDto> {
        delay(latencyMillis)
        val size = (limit ?: DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)
        return server.asUser { data ->
            scenarioFailure<HistoryPageDto>(data.historyScenario) ?: data.page(cursor, size)
        } ?: unauthorized()
    }

    private fun MockUserData.page(cursor: String?, size: Int): Response<HistoryPageDto> {
        val after = cursor?.let { positionOf(it) ?: return invalidCursor() }
        val ordered = history.sortedWith(NEWEST_FIRST)
        // The events strictly after the cursor in this order: later arrivals sit before it and never shift it.
        val rest =
            after?.let { position -> ordered.filter { NEWEST_FIRST.compare(it, position) > 0 } }
                ?: ordered
        val taken = rest.take(size)
        val next = if (rest.size > size) taken.last().let(::cursorOf) else null
        return Response.success(HistoryPageDto(taken.mapNotNull { dtoOf(it) }, next))
    }

    private fun MockUserData.dtoOf(event: StoredHistoryEvent): HistoryEventDto? {
        val at = Instant.ofEpochMilli(event.occurredAtMillis).toString()
        if (event.type == IMPORT_TYPE) {
            return HistoryEventDto(event.id, event.type, at, summary = event.summary)
        }
        val card = event.cardId?.let { cardOf(it) } ?: return null
        return HistoryEventDto(
            id = event.id,
            type = event.type,
            occurredAt = at,
            card = HistoryCardDto(card.id, card.name, card.setName, card.number),
            finish = event.finish,
            previousFinish = event.previousFinish,
            quantityDelta = event.quantityDelta
        )
    }

    private fun <T> scenarioFailure(scenario: String?): Response<T>? = when (scenario) {
        MockCatalogData.OFFLINE -> throw IOException("Simulated failure")

        MockCatalogData.SERVER_ERROR ->
            responses.error(MockResponses.HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")

        MockCatalogData.TOO_MANY_REQUESTS ->
            responses.error(MockResponses.HTTP_TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS")

        else -> null
    }

    private fun <T> unauthorized(): Response<T> =
        responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")

    private fun <T> invalidCursor(): Response<T> =
        responses.error(MockResponses.HTTP_BAD_REQUEST, "INVALID_CURSOR")

    companion object {
        private const val DEFAULT_LATENCY_MILLIS = 450L
        private const val DEFAULT_LIMIT = 20
        private const val MAX_LIMIT = 50

        /** Newest first; the identifier orders events of the same instant, so the order is total. */
        private val NEWEST_FIRST = compareByDescending<StoredHistoryEvent> { it.occurredAtMillis }
            .thenByDescending { it.id }

        // The cursor is opaque to the app: the instant and the identifier of the last event, encoded.
        private fun cursorOf(event: StoredHistoryEvent): String =
            Base64.getUrlEncoder().withoutPadding()
                .encodeToString("${event.occurredAtMillis}:${event.id}".encodeToByteArray())

        private fun positionOf(cursor: String): StoredHistoryEvent? = try {
            val (millis, id) = Base64.getUrlDecoder().decode(cursor).decodeToString().split(":")
            StoredHistoryEvent(id.toInt(), "", millis.toLong())
        } catch (_: IllegalArgumentException) {
            // Bad base64, bad numbers, or a wrong shape (the destructuring of a short list).
            null
        } catch (_: IndexOutOfBoundsException) {
            null
        }
    }
}
