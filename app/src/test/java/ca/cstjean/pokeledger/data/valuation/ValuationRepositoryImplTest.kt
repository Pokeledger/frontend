package ca.cstjean.pokeledger.data.valuation

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.valuation.remote.ValuationApi
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.valuation.ValuationResult
import java.math.BigDecimal
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.create

@RunWith(AndroidJUnit4::class)
class ValuationRepositoryImplTest {
    private val http = CoreHttpTestSupport()
    private val repository get() =
        ValuationRepositoryImpl(http.retrofit().create<ValuationApi>(), ApiCaller(http.json))

    @Before
    fun setUp() = http.start()

    @After
    fun tearDown() = http.close()

    @Test
    fun readsTheSameContractOverHttp_andRefreshBypassesCaches() = runTest {
        repeat(2) {
            http.enqueue(
                200,
                """{"currency":"CAD","estimatedAt":"2026-11-13T19:00:00Z","total":null,"items":[]}"""
            )
            val result = repository.estimate() as ValuationResult.Success
            assertNull(result.valuation.total)
            val request = http.server.takeRequest()
            assertEquals("/collection/valuation", request.url.encodedPath)
            assertEquals("GET", request.method)
            assertEquals("no-cache", request.headers["Cache-Control"])
        }
    }

    @Test
    fun aPricedAndAnUnknownFinish_decodeWithoutLosingTheirReferencesOrQuantities() = runTest {
        http.enqueue(
            200,
            """{"currency":"CAD","estimatedAt":"2026-11-13T19:00:00Z","total":"9.00","items":[""" +
                """{"id":"p1","cardId":"c1","name":"Eevee","finish":"holo","quantity":2,""" +
                """"price":{"amount":"4.50","source":"Example provider",""" +
                """"referencedAt":"2026-11-12T19:00:00Z"}},""" +
                """{"id":"p2","cardId":"c1","name":"Eevee","finish":"reverse","quantity":3,""" +
                """"missingReason":"unknown"}]}"""
        )
        val result = (repository.estimate() as ValuationResult.Success).valuation
        assertEquals(BigDecimal("9.00"), result.total)
        assertEquals(2, result.items.size)
        assertEquals("Example provider", result.items.first().price!!.source)
        assertEquals(
            Instant.parse("2026-11-12T19:00:00Z"),
            result.items.first().price!!.referencedAt
        )
        assertEquals(3L, result.unpricedCopies)
    }

    @Test
    fun httpErrorsRefusalsAndMalformedSuccessesStayErrors_notEmptyCollections() = runTest {
        listOf(
            401 to RequestFailure.SESSION_EXPIRED,
            403 to RequestFailure.SERVER,
            429 to RequestFailure.TOO_MANY_REQUESTS,
            503 to RequestFailure.SERVER,
            400 to RequestFailure.SERVER
        ).forEach { (status, failure) ->
            http.enqueueError(status, "REFUSED")
            assertEquals(ValuationResult.Failed(failure), repository.estimate())
        }
        listOf("{}", "null", """{"currency":"CAD","estimatedAt":"bad","total":null,"items":[]}""")
            .forEach {
                http.enqueue(200, it)
                assertEquals(ValuationResult.Failed(RequestFailure.SERVER), repository.estimate())
            }
    }
}
