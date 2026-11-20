package ca.cstjean.pokeledger.data.goals

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.goals.remote.GoalsApi
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.DeleteGoalResult
import ca.cstjean.pokeledger.domain.goals.GoalDraft
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import ca.cstjean.pokeledger.domain.goals.GoalResult
import ca.cstjean.pokeledger.domain.goals.GoalsResult
import ca.cstjean.pokeledger.domain.goals.MissingResult
import ca.cstjean.pokeledger.domain.goals.NameError
import ca.cstjean.pokeledger.domain.goals.Priority
import ca.cstjean.pokeledger.domain.goals.SaveGoalResult
import ca.cstjean.pokeledger.domain.goals.SetError
import ca.cstjean.pokeledger.domain.goals.SetGoalSecrets
import ca.cstjean.pokeledger.domain.goals.SetOptionsResult
import ca.cstjean.pokeledger.domain.goals.TargetError
import ca.cstjean.pokeledger.domain.goals.TargetInput
import ca.cstjean.pokeledger.domain.inventory.QuantityError
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.create

/** Real HTTP calls against a local server returning the payloads of docs/api/goals-contract.md. */
// Robolectric records android.util.Log, used when the HTTP stack fails unexpectedly.
@RunWith(AndroidJUnit4::class)
class GoalRepositoryImplTest {
    private val http = CoreHttpTestSupport()
    private val repository get() = GoalRepositoryImpl(
        http.retrofit().create<GoalsApi>(),
        http.retrofit().create<CatalogApi>(),
        ApiCaller(http.json)
    )
    private val target =
        """{"card":${CoreHttpTestSupport.CARD},"targetQuantity":2,"priority":"high","owned":1,"isSecret":false}"""
    private val secret =
        """{"card":${CoreHttpTestSupport.CARD.replace("c1", "c2")},"targetQuantity":1,""" +
            """"priority":"low","owned":0,"isSecret":true}"""
    private val goalJson =
        """{"id":"g1","name":"Compléter 151","kind":"set","setId":"151","setName":"151",""" +
            """"targets":[$target,$secret]}"""

    @Before
    fun setUp() = http.start()

    @After
    fun tearDown() = http.close()

    private val draft = GoalDraft(
        name = "  Compléter 151  ",
        kind = GoalKind.SET,
        setId = "151",
        defaultPriority = Priority.MEDIUM,
        targets = listOf(TargetInput("c1", 2, Priority.HIGH), TargetInput("c2", 1, Priority.LOW))
    )

    @Test
    fun creatingASetGoalSendsAllSecretsThroughTheExistingRoute() = runTest {
        val catalog = FakeCatalogRepository()
        catalog.searchResult = SearchResult.Success(
            PagedResult(
                listOf(card("c3", "Secret").copy(isSecret = true)),
                1,
                1
            )
        )
        val adapted = GoalRepositoryImpl(
            http.retrofit().create<GoalsApi>(),
            http.retrofit().create<CatalogApi>(),
            ApiCaller(http.json),
            SetGoalSecrets(catalog, FakeInventoryRepository())
        )
        http.enqueue(201, goalJson)
        assertTrue(adapted.create(draft) is SaveGoalResult.Saved)
        val sent = Json.parseToJsonElement(http.server.takeRequest().body!!.utf8()).jsonObject
        val targets = sent.getValue("targets").jsonArray
        assertEquals(
            listOf("c1", "c2", "c3"),
            targets.map {
                it.jsonObject.getValue("cardId").jsonPrimitive.content
            }
        )
        catalog.searchResult = SearchResult.Failed(RequestFailure.NETWORK)
        assertEquals(SaveGoalResult.Failed(RequestFailure.NETWORK), adapted.create(draft))
    }

    @Test
    fun list_readsTheSummaries_andLeavesOutAnUnknownKind() = runTest {
        http.enqueue(
            200,
            """{"items":[
                {"id":"g1","name":"Ma wishlist","kind":"wishlist","targetCount":3},
                {"id":"g2","name":"Compléter 151","kind":"set","setId":"151","setName":"151","targetCount":9},
                {"id":"g3","name":"Futur","kind":"bundle","targetCount":1}
            ]}"""
        )

        val result = repository.list() as GoalsResult.Success

        assertEquals(listOf("g1", "g2"), result.goals.map { it.id })
        assertEquals(GoalKind.SET, result.goals[1].kind)
        assertEquals("151", result.goals[1].setName)
        assertEquals(9, result.goals[1].targetCount)
        assertEquals("/goals", http.server.takeRequest().url.encodedPath)
    }

    @Test
    fun get_readsTheTargets_withOwnershipAndSecretFlag() = runTest {
        http.enqueue(200, goalJson)

        val goal = (repository.get("g1") as GoalResult.Success).goal

        assertEquals("Compléter 151", goal.name)
        assertEquals(2, goal.targets.size)
        assertEquals(1, goal.targets[0].owned)
        assertEquals(Priority.HIGH, goal.targets[0].priority)
        assertEquals(1, goal.secretTargets.size)
        assertEquals("/goals/g1", http.server.takeRequest().url.encodedPath)
    }

    @Test
    fun get_leavesOutATargetWithAnUnknownPriority_andRefusesAnUnknownKind() = runTest {
        http.enqueue(
            200,
            """{"id":"g1","name":"n","kind":"wishlist","targets":[
                {"card":${CoreHttpTestSupport.CARD},"targetQuantity":1,"priority":"urgent"}
            ]}"""
        )
        http.enqueue(200, """{"id":"g1","name":"n","kind":"bundle"}""")

        assertTrue((repository.get("g1") as GoalResult.Success).goal.targets.isEmpty())
        assertEquals(GoalResult.Failed(RequestFailure.SERVER), repository.get("g1"))
    }

    @Test
    fun get_ofAnotherAccountsGoal_isNotFound() = runTest {
        http.enqueueError(404, "GOAL_NOT_FOUND")
        http.enqueueError(404, "SOMETHING_ELSE")

        assertEquals(GoalResult.NotFound, repository.get("other"))
        assertEquals(GoalResult.Failed(RequestFailure.SERVER), repository.get("other"))
    }

    @Test
    fun get_withAServerFailure_doesNotReportAMissingGoal() = runTest {
        http.enqueue(500, "{}")

        assertEquals(GoalResult.Failed(RequestFailure.SERVER), repository.get("g1"))
        assertEquals("/goals/g1", http.server.takeRequest().url.encodedPath)
    }

    @Test
    fun setOptions_areTheSupportedExtensionsOfTheCatalog() = runTest {
        http.enqueue(
            200,
            """{"items":[{"id":"sv3pt5","name":"151","printedTotal":165},
                {"id":"old","name":"Old","supported":false}]}"""
        )

        val options = (repository.setOptions() as SetOptionsResult.Success).options

        assertEquals(listOf("sv3pt5"), options.map { it.id })
        assertEquals("/sets", http.server.takeRequest().url.encodedPath)
    }

    @Test
    fun list_readsTheProgress_andWithoutOneCountsNothingReached() = runTest {
        http.enqueue(
            200,
            """{"items":[
                {"id":"g1","name":"A","kind":"custom","targetCount":9,"progress":{"completed":6,"total":9}},
                {"id":"g2","name":"B","kind":"wishlist","targetCount":2}
            ]}"""
        )

        val goals = (repository.list() as GoalsResult.Success).goals

        assertEquals(GoalProgress(6, 9), goals[0].progress)
        assertEquals(67, goals[0].progress.percent)
        assertEquals(GoalProgress(0, 2), goals[1].progress)
    }

    @Test
    fun missing_readsTheCards_andLeavesOutAnUnknownPriority() = runTest {
        http.enqueue(
            200,
            """{"items":[
                {"card":${CoreHttpTestSupport.CARD},"missing":2,"priority":"high","goalCount":2},
                {"card":${CoreHttpTestSupport.CARD},"missing":1,"priority":"urgent"}
            ]}"""
        )
        http.enqueue(500, "{}")

        val cards = (repository.missing() as MissingResult.Success).cards

        assertEquals(1, cards.size)
        assertEquals(2, cards.single().missing)
        assertEquals(Priority.HIGH, cards.single().priority)
        assertEquals(2, cards.single().goalCount)
        assertEquals("/goals/missing", http.server.takeRequest().url.encodedPath)
        assertEquals(MissingResult.Failed(RequestFailure.SERVER), repository.missing())
    }

    @Test
    fun missing_refusedOrUnreachable_isAFailure() = runTest {
        http.enqueueError(404, "NOT_FOUND")

        assertEquals(MissingResult.Failed(RequestFailure.SERVER), repository.missing())
    }

    @Test
    fun create_sendsTheDraft_andReturnsTheSavedGoal() = runTest {
        http.enqueue(201, goalJson)

        val result = repository.create(draft) as SaveGoalResult.Saved

        assertEquals("g1", result.goal.id)
        val request = http.server.takeRequest()
        assertEquals("POST", request.method)
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("Compléter 151", body.getValue("name").jsonPrimitive.content)
        assertEquals("set", body.getValue("kind").jsonPrimitive.content)
        assertEquals("151", body.getValue("setId").jsonPrimitive.content)
        assertEquals("medium", body.getValue("defaultPriority").jsonPrimitive.content)
        val targets = body.getValue("targets").jsonArray
        assertEquals("c1", targets[0].jsonObject.getValue("cardId").jsonPrimitive.content)
        assertEquals(
            2,
            targets[0].jsonObject.getValue("targetQuantity").jsonPrimitive.content.toInt()
        )
        assertEquals("low", targets[1].jsonObject.getValue("priority").jsonPrimitive.content)
    }

    @Test
    fun create_ofAWishlist_doesNotSendAnExtension() = runTest {
        http.enqueue(201, goalJson)

        repository.create(draft.copy(kind = GoalKind.WISHLIST))

        val body = Json.parseToJsonElement(http.server.takeRequest().body!!.utf8()).jsonObject
        assertFalse(body.containsKey("setId"))
    }

    @Test
    fun create_refusedFields_areMappedToTheNameTheSetAndTheCards() = runTest {
        http.enqueueError(
            400,
            "VALIDATION_FAILED",
            "name" to "TOO_LONG",
            "setId" to "NOT_FOUND",
            "targets[0].targetQuantity" to "NOT_POSITIVE",
            "targets[1].cardId" to "DUPLICATE_CARD",
            "targets[1].priority" to "INVALID"
        )

        val rejection = (repository.create(draft) as SaveGoalResult.Rejected).rejection

        assertEquals(NameError.TOO_LONG, rejection.name)
        assertEquals(SetError.NOT_FOUND, rejection.set)
        assertEquals(TargetError.Quantity(QuantityError.NOT_POSITIVE), rejection.targets["c1"])
        // The first error of a card wins: the duplicate, not the priority.
        assertEquals(TargetError.Duplicate, rejection.targets["c2"])
    }

    @Test
    fun create_otherRefusedFields_fallBackToSafeDefaults() = runTest {
        http.enqueueError(
            400,
            "VALIDATION_FAILED",
            "name" to "WEIRD",
            "setId" to "WEIRD",
            "targets[0].cardId" to "CARD_NOT_FOUND",
            "targets[1].targetQuantity" to "WEIRD",
            "targets[1].priority" to "INVALID",
            "targets[9].cardId" to "CARD_NOT_FOUND"
        )

        val rejection = (repository.create(draft) as SaveGoalResult.Rejected).rejection

        assertEquals(NameError.REQUIRED, rejection.name)
        assertEquals(SetError.NOT_FOUND, rejection.set)
        assertEquals(TargetError.CardNotFound, rejection.targets["c1"])
        // A code the app does not know is a non-positive quantity; an unknown position is ignored.
        assertEquals(TargetError.Quantity(QuantityError.NOT_POSITIVE), rejection.targets["c2"])
        assertEquals(2, rejection.targets.size)
    }

    @Test
    fun create_withAnInvalidPriority_isMapped() = runTest {
        http.enqueueError(400, "VALIDATION_FAILED", "targets[0].priority" to "INVALID")

        val rejection = (repository.create(draft) as SaveGoalResult.Rejected).rejection

        assertEquals(TargetError.InvalidPriority, rejection.targets["c1"])
    }

    @Test
    fun create_refusedWithoutAKnownField_isAServerError() = runTest {
        http.enqueueError(400, "VALIDATION_FAILED", "kind" to "INVALID")

        assertEquals(SaveGoalResult.Failed(RequestFailure.SERVER), repository.create(draft))
    }

    @Test
    fun create_refusedWithAnIndexBeyondAnInt_isAServerErrorNotACrash() = runTest {
        http.enqueueError(
            400,
            "VALIDATION_FAILED",
            "targets[99999999999].cardId" to "CARD_NOT_FOUND"
        )

        assertEquals(SaveGoalResult.Failed(RequestFailure.SERVER), repository.create(draft))
    }

    @Test
    fun create_failures_areKept() = runTest {
        http.enqueueError(429, "TOO_MANY_REQUESTS")
        http.enqueueError(401, "UNAUTHORIZED")
        http.enqueue(500, "{}")
        http.enqueue(201, """{"id":"g1","name":"n","kind":"bundle"}""")

        assertEquals(
            SaveGoalResult.Failed(RequestFailure.TOO_MANY_REQUESTS),
            repository.create(draft)
        )
        assertEquals(
            SaveGoalResult.Failed(RequestFailure.SESSION_EXPIRED),
            repository.create(draft)
        )
        assertEquals(SaveGoalResult.Failed(RequestFailure.SERVER), repository.create(draft))
        assertEquals(SaveGoalResult.Failed(RequestFailure.SERVER), repository.create(draft))
    }

    @Test
    fun update_replacesTheNameAndTheTargets() = runTest {
        http.enqueue(200, goalJson)

        val result = repository.update(
            "g1",
            " Nouveau ",
            listOf(TargetInput("c1", 3, Priority.LOW))
        )

        assertTrue(result is SaveGoalResult.Saved)
        val request = http.server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/goals/g1", request.url.encodedPath)
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("Nouveau", body.getValue("name").jsonPrimitive.content)
        assertEquals(1, body.getValue("targets").jsonArray.size)
    }

    @Test
    fun update_ofAGoalThatIsGone_isNotFound() = runTest {
        http.enqueueError(404, "GOAL_NOT_FOUND")

        assertEquals(SaveGoalResult.NotFound, repository.update("g1", "n", emptyList()))
    }

    @Test
    fun delete_succeeds_andReportsAGoalAlreadyGone() = runTest {
        http.enqueue(200, """{"id":"g1"}""")
        http.enqueueError(404, "GOAL_NOT_FOUND")

        assertEquals(DeleteGoalResult.Deleted, repository.delete("g1"))
        assertEquals(DeleteGoalResult.NotFound, repository.delete("g1"))
        val request = http.server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/goals/g1", request.url.encodedPath)
    }

    @Test
    fun delete_failures_areKept() = runTest {
        http.enqueueError(404, "OTHER")
        http.enqueue(500, "{}")

        assertEquals(DeleteGoalResult.Failed(RequestFailure.SERVER), repository.delete("g1"))
        assertEquals(DeleteGoalResult.Failed(RequestFailure.SERVER), repository.delete("g1"))
    }

    @Test
    fun listAndSetOptions_failures_areKept() = runTest {
        http.enqueue(500, "{}")
        http.enqueueError(404, "OTHER")
        http.enqueue(500, "{}")
        http.enqueueError(404, "OTHER")

        assertEquals(GoalsResult.Failed(RequestFailure.SERVER), repository.list())
        assertEquals(GoalsResult.Failed(RequestFailure.SERVER), repository.list())
        assertEquals(SetOptionsResult.Failed(RequestFailure.SERVER), repository.setOptions())
        assertEquals(SetOptionsResult.Failed(RequestFailure.SERVER), repository.setOptions())
    }

    @Test
    fun aDroppedConnection_isANetworkFailure() = runTest {
        val offline = repository
        http.close()

        assertEquals(GoalsResult.Failed(RequestFailure.NETWORK), offline.list())
    }

    @Test
    fun list_readsTheCopiesAndTheSecretProgressGivenByTheService() = runTest {
        http.enqueue(
            200,
            """{"items":[
                {"id":"g1","name":"A","kind":"set","setName":"151","targetCount":10,
                 "progress":{"completed":6,"total":9,"acquired":12,"target":15,"missing":3},
                 "secretProgress":{"completed":0,"total":1,"acquired":0,"target":1,"missing":1}},
                {"id":"g2","name":"B","kind":"wishlist","targetCount":2,
                 "progress":{"completed":0,"total":2,"acquired":1,"target":4}}
            ]}"""
        )

        val goals = (repository.list() as GoalsResult.Success).goals

        assertEquals(GoalProgress(6, 9, acquired = 12, target = 15, missing = 3), goals[0].progress)
        assertEquals(
            GoalProgress(0, 1, acquired = 0, target = 1, missing = 1),
            goals[0].secretProgress
        )
        // Without a missing count, the shortfall is derived from the copies given.
        assertEquals(3, goals[1].progress.missing)
        assertNull(goals[1].secretProgress)
    }

    @Test
    fun list_withoutCopies_showsNoneInsteadOfInventingThem() = runTest {
        http.enqueue(
            200,
            """{"items":[{"id":"g1","name":"A","kind":"custom","targetCount":2,
                "progress":{"completed":1,"total":2}}]}"""
        )

        val progress = (repository.list() as GoalsResult.Success).goals.single().progress

        assertFalse(progress.hasCopies)
        assertEquals(0, progress.missing)
    }
}
