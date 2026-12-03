package ca.cstjean.pokeledger.data.binders

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.binders.remote.BindersApi
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.domain.binders.AddToBinderResult
import ca.cstjean.pokeledger.domain.binders.BinderNameError
import ca.cstjean.pokeledger.domain.binders.BinderResult
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.binders.BinderSummary
import ca.cstjean.pokeledger.domain.binders.BindersResult
import ca.cstjean.pokeledger.domain.binders.DeleteBinderResult
import ca.cstjean.pokeledger.domain.binders.LineageCoverage
import ca.cstjean.pokeledger.domain.binders.RemoveFromBinderResult
import ca.cstjean.pokeledger.domain.binders.ReorderResult
import ca.cstjean.pokeledger.domain.binders.SaveBinderResult
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.create

/** Real HTTP calls against a local server returning the payloads of docs/api/binders-contract.md. */
// Robolectric records android.util.Log, used when the HTTP stack fails unexpectedly.
@RunWith(AndroidJUnit4::class)
class BinderRepositoryImplTest {
    private val http = CoreHttpTestSupport()
    private val repository get() =
        BinderRepositoryImpl(http.retrofit().create<BindersApi>(), ApiCaller(http.json))
    private val possession =
        """{"id":"p1","card":${CoreHttpTestSupport.CARD},"finish":"holo","quantity":3,"duplicates":2}"""
    private val binderJson =
        """{"id":"b1","name":"Famille Évoli","sort":"lineage","entries":[""" +
            """{"id":"e1","possession":$possession,"position":2},""" +
            """{"id":"e2","possession":${possession.replace("holo", "sparkle")},"position":1}""" +
            """],"coverage":{"known":1,"total":2}}"""

    @Before
    fun setUp() = http.start()

    @After
    fun tearDown() = http.close()

    @Test
    fun list_readsTheSummaries_andWhichPossessionsOfTheCardEachHolds() = runTest {
        http.enqueue(
            200,
            """{"items":[
                {"id":"b1","name":"Famille Évoli","cardCount":6,"possessionIds":["p1","p2"]},
                {"id":"b2","name":"À échanger","cardCount":0}
            ]}"""
        )

        val result = repository.list(cardId = "sv3pt5-133") as BindersResult.Success

        assertEquals(listOf("Famille Évoli", "À échanger"), result.binders.map { it.name })
        assertEquals(setOf("p1", "p2"), result.binders[0].possessionIds)
        assertEquals(emptySet<String>(), result.binders[1].possessionIds)
        val request = http.server.takeRequest()
        assertEquals(
            "/binders?cardId=sv3pt5-133",
            request.url.encodedPath + "?" + request.url.query
        )
    }

    @Test
    fun list_withoutACard_sendsNoFilter() = runTest {
        http.enqueue(200, """{"items":[]}""")

        assertEquals(BindersResult.Success(emptyList()), repository.list())

        assertNull(http.server.takeRequest().url.queryParameter("cardId"))
    }

    @Test
    fun list_failures_areSortedByCause() = runTest {
        http.enqueueError(401, "UNAUTHORIZED")
        assertEquals(
            BindersResult.Failed(RequestFailure.SESSION_EXPIRED),
            repository.list()
        )
        http.enqueueError(429, "TOO_MANY_REQUESTS")
        assertEquals(
            BindersResult.Failed(RequestFailure.TOO_MANY_REQUESTS),
            repository.list()
        )
        http.enqueueError(400, "VALIDATION_FAILED")
        assertEquals(BindersResult.Failed(RequestFailure.SERVER), repository.list())
    }

    @Test
    fun get_asksForTheSort_andReadsTheCards_leavingOutAnUnknownFinish() = runTest {
        http.enqueue(200, binderJson)

        val result = repository.get("b1", BinderSort.LINEAGE) as BinderResult.Success

        assertEquals("sort=lineage", http.server.takeRequest().url.query)
        assertEquals(BinderSort.LINEAGE, result.binder.sort)
        assertEquals(LineageCoverage(1, 2), result.binder.coverage)
        assertEquals(1, result.binder.entries.size)
        assertEquals("e1", result.binder.entries[0].id)
        assertEquals(2, result.binder.entries[0].position)
        assertEquals(Finish.HOLO, result.binder.entries[0].possession.finish)
        assertEquals(3, result.binder.entries[0].possession.quantity)
    }

    @Test
    fun get_anUnknownSortAnswer_fallsBackToThePersonalOrder() = runTest {
        http.enqueue(200, """{"id":"b1","name":"x","sort":"weird","entries":[]}""")

        val result = repository.get("b1") as BinderResult.Success

        assertEquals(BinderSort.CUSTOM, result.binder.sort)
        assertNull(result.binder.coverage)
    }

    @Test
    fun get_failures() = runTest {
        http.enqueueError(404, "BINDER_NOT_FOUND")
        assertEquals(BinderResult.NotFound, repository.get("b9"))
        http.enqueueError(404, "SOMETHING_ELSE")
        assertEquals(BinderResult.Failed(RequestFailure.SERVER), repository.get("b9"))
        http.enqueueError(401, "UNAUTHORIZED")
        assertEquals(BinderResult.Failed(RequestFailure.SESSION_EXPIRED), repository.get("b9"))
    }

    @Test
    fun create_sendsTheTrimmedName_andReadsTheBinder() = runTest {
        http.enqueue(201, """{"id":"b1","name":"Famille Évoli","cardCount":0}""")

        val result = repository.create("  Famille Évoli  ") as SaveBinderResult.Saved

        assertEquals("b1", result.binder.id)
        val request = http.server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/binders", request.url.encodedPath)
        val body = http.json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("Famille Évoli", body.getValue("name").jsonPrimitive.content)
    }

    @Test
    fun update_usesPutWithTheColourAndRevision_andSortsTheRefusals() = runTest {
        val b1 = BinderSummary("b1", "Ancien", 2, revision = 4)
        http.enqueue(
            200,
            """{"id":"b1","name":"Nouveau","cardCount":2,"color":"#1565C0","revision":5}"""
        )
        val saved = repository.update(b1, "Nouveau", "#1565C0") as SaveBinderResult.Saved
        assertEquals("#1565C0", saved.binder.color)
        assertEquals(5, saved.binder.revision)
        val request = http.server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/binders/b1", request.url.encodedPath)
        val sent = http.json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("4", sent.getValue("expectedRevision").jsonPrimitive.content)
        assertEquals("#1565C0", sent.getValue("color").jsonPrimitive.content)
        http.enqueueError(409, "REVISION_CONFLICT")
        assertEquals(SaveBinderResult.Conflict, repository.update(b1, "x", null))

        http.enqueueError(400, "VALIDATION_FAILED", "name" to "REQUIRED")
        assertEquals(
            SaveBinderResult.Rejected(BinderNameError.REQUIRED),
            repository.update(BinderSummary("b1", "A", 0), " ", null)
        )
        http.enqueueError(400, "VALIDATION_FAILED", "name" to "TOO_LONG")
        assertEquals(
            SaveBinderResult.Rejected(BinderNameError.TOO_LONG),
            repository.create("x")
        )
        http.enqueueError(404, "BINDER_NOT_FOUND")
        assertEquals(
            SaveBinderResult.NotFound,
            repository.update(BinderSummary("b9", "A", 0), "x", null)
        )
        http.enqueueError(400, "VALIDATION_FAILED", "name" to "MYSTERY")
        assertEquals(SaveBinderResult.Failed(RequestFailure.SERVER), repository.create("x"))
        http.enqueueError(500, "INTERNAL_ERROR")
        assertEquals(SaveBinderResult.Failed(RequestFailure.SERVER), repository.create("x"))
    }

    @Test
    fun delete_succeeds_orIsAlreadyGone_orFails() = runTest {
        http.enqueue(200, """{"id":"b1"}""")
        assertEquals(DeleteBinderResult.Deleted, repository.delete("b1"))
        val request = http.server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/binders/b1", request.url.encodedPath)

        http.enqueueError(404, "BINDER_NOT_FOUND")
        assertEquals(DeleteBinderResult.NotFound, repository.delete("b1"))
        http.enqueueError(409, "SOMETHING")
        assertEquals(DeleteBinderResult.Failed(RequestFailure.SERVER), repository.delete("b1"))
        http.enqueueError(429, "TOO_MANY_REQUESTS")
        assertEquals(
            DeleteBinderResult.Failed(RequestFailure.TOO_MANY_REQUESTS),
            repository.delete("b1")
        )
    }

    @Test
    fun add_sendsThePossession_andSortsTheRefusals() = runTest {
        http.enqueue(
            201,
            """{"id":"b1","name":"A","sort":"custom","revision":3,""" +
                """"entries":[{"id":"e1","possession":$possession,"position":1}]}"""
        )
        assertEquals(AddToBinderResult.Added, repository.add("b1", "p1", 2))
        val request = http.server.takeRequest()
        assertEquals("/binders/b1/items", request.url.encodedPath)
        val body = http.json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("p1", body.getValue("itemId").jsonPrimitive.content)
        assertEquals("2", body.getValue("expectedRevision").jsonPrimitive.content)
        http.enqueueError(409, "CARD_ALREADY_IN_BINDER")
        assertEquals(AddToBinderResult.AlreadyIn, repository.add("b1", "p1", 2))
        // Core v0.3.3 never answers REVISION_CONFLICT to an add (P2A26E1-216): any other 409 is a server error.
        http.enqueueError(409, "REVISION_CONFLICT")
        assertEquals(AddToBinderResult.Failed(RequestFailure.SERVER), repository.add("b1", "p1", 2))

        http.enqueueError(409, "ALREADY_IN_BINDER")
        assertEquals(AddToBinderResult.AlreadyIn, repository.add("b1", "p1", 2))
        http.enqueueError(404, "POSSESSION_NOT_FOUND")
        assertEquals(AddToBinderResult.PossessionNotFound, repository.add("b1", "p1", 2))
        http.enqueueError(404, "BINDER_NOT_FOUND")
        assertEquals(AddToBinderResult.BinderNotFound, repository.add("b1", "p1", 2))
        http.enqueueError(400, "WHATEVER")
        assertEquals(AddToBinderResult.Failed(RequestFailure.SERVER), repository.add("b1", "p1", 2))
        http.enqueueError(401, "UNAUTHORIZED")
        assertEquals(
            AddToBinderResult.Failed(RequestFailure.SESSION_EXPIRED),
            repository.add("b1", "p1", 2)
        )
    }

    @Test
    fun remove_takesTheEntryOut_orItIsAlreadyOut() = runTest {
        http.enqueue(200, """{"id":"b1","name":"A","sort":"custom","revision":4,"entries":[]}""")
        assertEquals(RemoveFromBinderResult.Removed, repository.remove("b1", "p1", 3))
        val request = http.server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/binders/b1/items/p1", request.url.encodedPath)
        assertEquals("3", request.url.queryParameter("expectedRevision"))

        http.enqueueError(404, "ENTRY_NOT_FOUND")
        assertEquals(RemoveFromBinderResult.NotFound, repository.remove("b1", "p1", 3))
        http.enqueueError(404, "BINDER_NOT_FOUND")
        assertEquals(RemoveFromBinderResult.NotFound, repository.remove("b1", "p1", 3))
        http.enqueueError(409, "REVISION_CONFLICT")
        assertEquals(RemoveFromBinderResult.Conflict, repository.remove("b1", "p1", 3))
        http.enqueueError(409, "OTHER")
        assertEquals(
            RemoveFromBinderResult.Failed(RequestFailure.SERVER),
            repository.remove("b1", "p1", 3)
        )
    }

    @Test
    fun reorder_sendsTheWholeOrder_andReadsTheSavedBinder() = runTest {
        http.enqueue(200, binderJson.replace("\"lineage\"", "\"custom\""))

        val result = repository.reorder("b1", listOf("e2", "e1"), 6) as ReorderResult.Saved

        val request = http.server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/binders/b1/order", request.url.encodedPath)
        val body = http.json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals(
            listOf("e2", "e1"),
            body.getValue("entryIds").jsonArray.map { it.jsonPrimitive.content }
        )
        assertEquals("6", body.getValue("expectedRevision").jsonPrimitive.content)
        assertEquals(BinderSort.CUSTOM, result.binder.sort)
    }

    @Test
    fun reorder_failures() = runTest {
        http.enqueueError(409, "REVISION_CONFLICT")
        assertEquals(ReorderResult.OutOfDate, repository.reorder("b1", listOf("e1"), 0))
        http.enqueueError(400, "INVALID_ORDER")
        assertEquals(ReorderResult.OutOfDate, repository.reorder("b1", listOf("e1"), 0))
        http.enqueueError(404, "BINDER_NOT_FOUND")
        assertEquals(ReorderResult.NotFound, repository.reorder("b1", listOf("e1"), 0))
        http.enqueueError(400, "VALIDATION_FAILED")
        assertEquals(
            ReorderResult.Failed(RequestFailure.SERVER),
            repository.reorder("b1", listOf("e1"), 0)
        )
        http.enqueueError(429, "TOO_MANY_REQUESTS")
        assertEquals(
            ReorderResult.Failed(RequestFailure.TOO_MANY_REQUESTS),
            repository.reorder("b1", listOf("e1"), 0)
        )
    }

    @Test
    fun list_withAName_sendsTheTrimmedSearch_andWithoutOneNone() = runTest {
        http.enqueue(200, """{"items":[]}""")
        http.enqueue(200, """{"items":[]}""")
        http.enqueue(200, """{"items":[]}""")

        repository.list(cardId = "c1", name = "  évoli ")
        repository.list(name = "   ")
        repository.list()

        val first = http.server.takeRequest().url
        assertEquals("évoli", first.queryParameter("name"))
        assertEquals("c1", first.queryParameter("cardId"))
        assertNull(http.server.takeRequest().url.queryParameter("name"))
        assertNull(http.server.takeRequest().url.queryParameter("name"))
    }
}
