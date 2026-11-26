package ca.cstjean.pokeledger.data.history.mock

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.common.mock.MockIdentity
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockUserData
import ca.cstjean.pokeledger.data.common.mock.StoredHistoryEvent
import ca.cstjean.pokeledger.data.history.IMPORT_TYPE
import ca.cstjean.pokeledger.data.history.remote.HistoryApi
import ca.cstjean.pokeledger.data.history.remote.HistoryCardDto
import ca.cstjean.pokeledger.data.history.remote.HistoryEventDto
import ca.cstjean.pokeledger.data.history.remote.HistoryPageDto
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi.Companion.cardOf
import ca.cstjean.pokeledger.domain.history.HistoryOrder
import ca.cstjean.pokeledger.domain.history.HistoryType
import ca.cstjean.pokeledger.domain.history.MovementKind
import java.io.IOException
import java.time.Instant
import java.util.Base64
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Simulated history, enabled by `pokeledger.mock.history=true`. The events belong to the
 * signed-in account and are kept by [MockServer]; the simulated inventory writes one for each validated
 * addition, removal or correction, in the same step as the change (RM-HIS-01, RM-HIS-03), and a refused
 * request writes none. It applies docs/api/history.md: newest first by default (`type` and `order` narrow
 * and reverse it), ties broken by the identifier, paging by an opaque cursor so that events arriving
 * meanwhile never repeat a line (RM-HIS-05), no session answers `401`. An account without events (the admin) shows the empty history. The accounts of [MockHistoryScenarios]
 * make it fail (`offline`, `servererror`, `toomany`).
 */
class MockHistoryApi(json: Json, private val server: MockServer, private val latencyMillis: Long) :
    HistoryApi {
    private val responses = MockResponses(json)

    @Inject
    constructor(json: Json, server: MockServer) : this(json, server, DEFAULT_LATENCY_MILLIS)

    override suspend fun events(
        cursor: String?,
        limit: Int?,
        type: String?,
        order: String?
    ): Response<HistoryPageDto> {
        val identity = server.currentIdentity()
        delay(latencyMillis)
        val size = limit ?: DEFAULT_LIMIT
        val kind = type?.let { HistoryType.fromApi(it) }
        val sorting = order?.let { HistoryOrder.fromApi(it) }
        val unknownType = type != null && kind == null
        val unknownOrder = order != null && sorting == null
        // A limit outside 1..50 is refused, never adjusted silently.
        if (unknownType || unknownOrder || size !in 1..MAX_LIMIT) return invalidQuery()
        return server.asUser(identity, persist = false) { data ->
            // An account without events gets an honest empty history, never examples.
            scenarioFailure<HistoryPageDto>(data.historyScenario)
                ?: data.page(cursor, size, kind, sorting ?: HistoryOrder.NEWEST_FIRST)
        } ?: unauthorized()
    }

    private fun MockUserData.page(
        cursor: String?,
        size: Int,
        kind: HistoryType?,
        sorting: HistoryOrder
    ): Response<HistoryPageDto> {
        val after = cursor?.let { positionOf(it) ?: return invalidCursor() }
        val order = comparatorOf(sorting)
        val ordered = history.filter { kind == null || it.type == kind.apiValue }.sortedWith(order)
        // The events strictly after the cursor in this order: later arrivals sit before it and never shift it.
        val rest =
            after?.let { position -> ordered.filter { order.compare(it, position) > 0 } }
                ?: ordered
        val taken = rest.take(size)
        val next = if (rest.size > size) taken.last().let(::cursorOf) else null
        return Response.success(HistoryPageDto(taken.mapNotNull { dtoOf(it) }, next))
    }

    private fun MockUserData.dtoOf(event: StoredHistoryEvent): HistoryEventDto? {
        val at = Instant.ofEpochMilli(event.occurredAtMillis).toString()
        val card = event.cardId?.let { cardOf(it) }
        return when {
            event.type == IMPORT_TYPE ->
                HistoryEventDto(event.id, event.type, at, summary = event.summary)

            card == null -> null

            else -> HistoryEventDto(
                id = event.id,
                type = event.type,
                occurredAt = at,
                card = HistoryCardDto(card.id, card.name, card.setName, card.number),
                finish = event.finish,
                previousFinish = event.previousFinish,
                quantityDelta = event.quantityDelta,
                // Like Core: `scanned` only on an acquisition, false when it was not recorded.
                scanned = (event.scanned == true).takeIf { event.type == ACQUISITION_TYPE }
            )
        }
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

    private fun <T> invalidQuery(): Response<T> =
        responses.error(MockResponses.HTTP_BAD_REQUEST, "INVALID_QUERY")

    private fun <T> invalidCursor(): Response<T> =
        responses.error(MockResponses.HTTP_BAD_REQUEST, "INVALID_CURSOR")

    companion object {
        private const val DEFAULT_LATENCY_MILLIS = 0L
        private const val DEFAULT_LIMIT = 20
        private const val MAX_LIMIT = 50

        /** By date, then by identifier for events of the same instant, so the order is total. */
        private fun comparatorOf(order: HistoryOrder): Comparator<StoredHistoryEvent> =
            when (order) {
                HistoryOrder.NEWEST_FIRST ->
                    compareByDescending<StoredHistoryEvent> { it.occurredAtMillis }
                        .thenByDescending { it.id }

                HistoryOrder.OLDEST_FIRST ->
                    compareBy<StoredHistoryEvent> { it.occurredAtMillis }.thenBy { it.id }
            }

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

private val ACQUISITION_TYPE = MovementKind.ACQUISITION.apiValue
