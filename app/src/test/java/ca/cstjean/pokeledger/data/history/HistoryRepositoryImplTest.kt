package ca.cstjean.pokeledger.data.history

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.history.remote.HistoryApi
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.history.CardMovement
import ca.cstjean.pokeledger.domain.history.HistoryOrder
import ca.cstjean.pokeledger.domain.history.HistoryPage
import ca.cstjean.pokeledger.domain.history.HistoryQuery
import ca.cstjean.pokeledger.domain.history.HistoryResult
import ca.cstjean.pokeledger.domain.history.HistoryType
import ca.cstjean.pokeledger.domain.history.ImportEvent
import ca.cstjean.pokeledger.domain.history.ImportSummary
import ca.cstjean.pokeledger.domain.history.MovementKind
import java.time.Instant
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/** Real HTTP calls against a local server returning the payloads of docs/api/history.md. */
// Robolectric records android.util.Log, used when the HTTP stack fails unexpectedly.
@RunWith(AndroidJUnit4::class)
class HistoryRepositoryImplTest {
    private val http = CoreHttpTestSupport()
    private val repository get() =
        HistoryRepositoryImpl(http.retrofit().create<HistoryApi>(), ApiCaller(http.json))

    private val page =
        """{"items":[""" +
            """{"id":412,"type":"import","occurredAt":"2026-11-10T19:04:12.000Z",""" +
            """"summary":{"copiesAdded":214,"cardsCreated":160,"cardsUpdated":40,""" +
            """"unrecognized":3}},""" +
            """{"id":411,"type":"acquisition","occurredAt":"2026-11-10T14:22:05.000Z",""" +
            """"card":{"id":"sv3pt5-133","name":"Eevee","setName":"151","number":"133"},""" +
            """"finish":"holo","quantityDelta":2},""" +
            """{"id":409,"type":"correction","occurredAt":"2026-11-09T08:10:44.000Z",""" +
            """"card":{"id":"sv3pt5-25","name":"Pikachu"},"finish":"reverse",""" +
            """"previousFinish":"normal","quantityDelta":1,"extra":true},""" +
            """{"id":407,"type":"removal","occurredAt":"2026-11-08T20:01:30.000Z",""" +
            """"card":{"id":"sv1-189","name":"Charizard ex"},"finish":"normal",""" +
            """"quantityDelta":-2}""" +
            """],"nextCursor":"abc"}"""

    @Before
    fun setUp() = http.start()

    @After
    fun tearDown() = http.close()

    @Test
    fun theFirstPage_isReadWithoutCursor_andMapsEveryKindOfEvent() = runTest {
        http.enqueue(200, page)

        val result = repository.events() as HistoryResult.Success

        val request = http.server.takeRequest()
        assertEquals("/history/events", request.url.encodedPath)
        assertNull(request.url.queryParameter("cursor"))
        assertEquals("abc", result.page.nextCursor)
        val events = result.page.events
        val (import, acquisition, correction) = events
        val removal = events[3]
        assertEquals(
            ImportEvent(
                412,
                Instant.parse("2026-11-10T19:04:12Z"),
                ImportSummary(214, 160, 40, 3)
            ),
            import
        )
        assertEquals(MovementKind.ACQUISITION, (acquisition as CardMovement).kind)
        assertEquals(2, acquisition.quantityDelta)
        assertEquals("151", acquisition.card.setName)
        assertEquals(Finish.HOLO, acquisition.finish)
        val fix = correction as CardMovement
        assertEquals(Finish.NORMAL, fix.previousFinish)
        assertEquals(Finish.REVERSE, fix.finish)
        assertNull(fix.card.number)
        assertEquals(-2, (removal as CardMovement).quantityDelta)
    }

    @Test
    fun aQuery_sendsItsTypeAndItsOrder_butNotTheDefaultOrder() = runTest {
        http.enqueue(200, """{"items":[],"nextCursor":null}""")
        http.enqueue(200, """{"items":[],"nextCursor":null}""")

        repository.events(null, HistoryQuery(HistoryType.REMOVAL, HistoryOrder.OLDEST_FIRST))
        repository.events(null, HistoryQuery(HistoryType.IMPORT))

        val oldest = http.server.takeRequest().url
        val newest = http.server.takeRequest().url
        assertEquals("removal", oldest.queryParameter("type"))
        assertEquals("asc", oldest.queryParameter("order"))
        assertEquals("import", newest.queryParameter("type"))
        assertNull(newest.queryParameter("order"))
    }

    @Test
    fun withoutAQuery_neitherTheTypeNorTheOrderIsSent() = runTest {
        http.enqueue(200, """{"items":[],"nextCursor":null}""")

        repository.events()

        val url = http.server.takeRequest().url
        assertNull(url.queryParameter("type"))
        assertNull(url.queryParameter("order"))
    }

    @Test
    fun theNextPage_sendsTheCursorItWasGiven_untouched() = runTest {
        http.enqueue(200, """{"items":[],"nextCursor":null}""")

        val result = repository.events("MjAyNi0xMS0wOA") as HistoryResult.Success

        assertEquals("MjAyNi0xMS0wOA", http.server.takeRequest().url.queryParameter("cursor"))
        assertTrue(result.page.events.isEmpty())
        assertNull(result.page.nextCursor)
    }

    @Test
    fun anEmptyHistory_isASuccess_notAnError() = runTest {
        http.enqueue(200, """{"items":[]}""")

        assertEquals(
            HistoryResult.Success(HistoryPage(emptyList(), null)),
            repository.events()
        )
    }

    @Test
    fun aSessionLost_isReported() = runTest {
        http.enqueueError(401, "UNAUTHORIZED")

        assertEquals(HistoryResult.Failed(RequestFailure.SESSION_EXPIRED), repository.events())
    }

    @Test
    fun tooManyRequests_isReported() = runTest {
        http.enqueue(429, "{}")

        assertEquals(HistoryResult.Failed(RequestFailure.TOO_MANY_REQUESTS), repository.events())
    }

    @Test
    fun aRefusedCursor_andAServerError_areServerProblems() = runTest {
        http.enqueueError(400, "INVALID_CURSOR")
        http.enqueueError(500, "INTERNAL_ERROR")
        http.enqueue(200, "not json")

        assertEquals(HistoryResult.Failed(RequestFailure.SERVER), repository.events("x"))
        assertEquals(HistoryResult.Failed(RequestFailure.SERVER), repository.events())
        assertEquals(HistoryResult.Failed(RequestFailure.SERVER), repository.events())
    }

    @Test
    fun aServerThatIsDown_isANetworkFailure() = runTest {
        // Nothing listens on port 1: the connection is refused.
        val retrofit = Retrofit.Builder()
            .baseUrl("http://localhost:1/")
            .client(OkHttpClient())
            .addConverterFactory(http.json.asConverterFactory("application/json".toMediaType()))
            .build()
        val down = HistoryRepositoryImpl(retrofit.create<HistoryApi>(), ApiCaller(http.json))

        assertEquals(HistoryResult.Failed(RequestFailure.NETWORK), down.events())
    }
}
