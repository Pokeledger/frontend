package ca.cstjean.pokeledger.data.goals

import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.goals.mock.MockGoalsApi
import ca.cstjean.pokeledger.data.goals.remote.GoalCreateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalDto
import ca.cstjean.pokeledger.data.goals.remote.GoalProgressDto
import ca.cstjean.pokeledger.data.goals.remote.GoalUpdateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** The simulated goals service applies the rules of docs/api/goals-contract.md, and refuses what the server would. */
class MockGoalsApiTest {
    private val test = TestServer(TestServer::emptySeed)
    private val inventory = MockInventoryApi(test.json, test.server, latencyMillis = 0)
    private val api = MockGoalsApi(test.json, test.server, latencyMillis = 0)

    @Before
    fun signIn() = runTest { test.signIn() }

    private fun target(cardId: String, quantity: Int = 1, priority: String = "high") =
        TargetRequestDto(cardId, quantity, priority)

    private fun request(
        name: String = "Ma wishlist",
        kind: String = "wishlist",
        setId: String? = null,
        priority: String = "medium",
        targets: List<TargetRequestDto> = emptyList()
    ) = GoalCreateRequestDto(name, kind, setId, priority, targets)

    private suspend fun create(request: GoalCreateRequestDto): GoalDto {
        val response = api.createGoal(request)
        assertEquals(201, response.code())
        return response.body()!!
    }

    private suspend fun own(cardId: String, finish: String = "normal", quantity: Int = 1) {
        inventory.addItem(AddItemRequestDto(cardId, finish, quantity))
    }

    @Test
    fun theDefaultLatencyConstructorExists() {
        MockGoalsApi(test.json, test.server)
    }

    @Test
    fun withoutSession_everyRouteAnswers401() = runTest {
        test.token = null

        assertEquals(401, api.listGoals().code())
        assertEquals(401, api.missingCards().code())
        assertEquals(401, api.getGoal("x").code())
        assertEquals(401, api.createGoal(request()).code())
        assertEquals(401, api.updateGoal("x", GoalUpdateRequestDto("n", emptyList())).code())
        assertEquals(401, api.deleteGoal("x").code())
    }

    @Test
    fun atTheStart_thereIsNoGoal() = runTest {
        assertTrue(api.listGoals().body()!!.items.isEmpty())
        assertTrue(api.missingCards().body()!!.items.isEmpty())
    }

    @Test
    fun aWishlist_keepsItsTargets_withoutCreatingAPossession() = runTest {
        val created = create(
            request(targets = listOf(target(EEVEE, 3, "low"), target(PIKACHU)))
        )

        // By extension, then number: Pikachu (025) before Eevee (133).
        assertEquals(listOf("Pikachu", "Eevee"), created.targets.map { it.card.name })
        assertEquals(3, created.targets[1].targetQuantity)
        assertEquals("low", created.targets[1].priority)
        assertTrue(created.targets.all { it.owned == 0 })
        // RM-GOL-04: wanting a card never adds it to the inventory.
        assertEquals(0, inventory.listItems(1, 50).body()!!.total)
    }

    @Test
    fun aGoalWithNoCard_isValid_andHasNothingToComplete() = runTest {
        val created = create(request(kind = "custom"))

        assertTrue(created.targets.isEmpty())
        assertEquals(
            GoalProgressDto(0, 0, 0, 0, 0),
            api.listGoals().body()!!.items.single().progress
        )
    }

    @Test
    fun theOwnedQuantity_isTheTotalOfEveryFinish_andFollowsTheInventory() = runTest {
        own(EEVEE, "normal", 1)
        own(EEVEE, "holo", 2)
        val created = create(request(targets = listOf(target(EEVEE, 5))))

        assertEquals(3, created.targets.single().owned)
        own(EEVEE, "holo", 4)
        assertEquals(7, api.getGoal(created.id).body()!!.targets.single().owned)
    }

    @Test
    fun addingAWantedCard_raisesTheProgress() = runTest {
        val created = create(request(targets = listOf(target(EEVEE, 2), target(PIKACHU))))
        assertEquals(GoalProgressDto(0, 2, 0, 3, 3), created.progress)

        own(PIKACHU)
        own(EEVEE)
        // One copy of two: Eevee is not reached yet.
        assertEquals(
            GoalProgressDto(1, 2, 2, 3, 1),
            api.listGoals().body()!!.items.single().progress
        )

        own(EEVEE, "holo")
        assertEquals(GoalProgressDto(2, 2, 3, 3, 0), api.getGoal(created.id).body()!!.progress)
    }

    @Test
    fun theSameCard_inTwoGoals_isCountedIndependentlyWithoutReservation() = runTest {
        own(EEVEE, quantity = 3)
        val first = create(request(name = "G1", targets = listOf(target(EEVEE, 2))))
        val second = create(request(name = "G2", targets = listOf(target(EEVEE, 4))))

        assertEquals(3, first.targets.single().owned)
        assertEquals(3, second.targets.single().owned)
        assertEquals(GoalProgressDto(1, 1, 2, 2, 0), first.progress)
        assertEquals(GoalProgressDto(0, 1, 3, 4, 1), second.progress)
        assertEquals(3, inventory.listItems(1, 50).body()!!.items.single().quantity)
    }

    @Test
    fun anExtensionGoalIncludesAllSecretsOutsideItsBaseProgress() = runTest {
        val created = create(request(name = "151", kind = "set", setId = SET_151, priority = "low"))

        assertEquals("151", created.setName)
        assertEquals(BASE_151 + 1, created.targets.size)
        assertTrue(created.targets.all { it.priority == "low" && it.targetQuantity == 1 })
        assertEquals(1, created.targets.count { it.isSecret == true })
        assertTrue(created.targets.any { it.card.name == "Charizard ex" })
        assertEquals(BASE_151, created.progress!!.total)
        assertEquals(BASE_151 + 1, api.listGoals().body()!!.items.single().targetCount)
    }

    @Test
    fun anExplicitSecretTargetStaysOutOfTheSetProgress() = runTest {
        own(CHARIZARD, "holo")
        val created = create(
            request(
                name = "151",
                kind = "set",
                setId = SET_151,
                targets = listOf(target(CHARIZARD))
            )
        )

        assertEquals(BASE_151 + 1, created.targets.size)
        assertEquals(
            listOf("Charizard ex"),
            created.targets.filter {
                it.isSecret == true
            }.map { it.card.name }
        )
        // RM-GOL-09: the secret card is owned, yet the base set progress does not move.
        assertEquals(GoalProgressDto(0, BASE_151, 0, BASE_151, BASE_151), created.progress)
    }

    @Test
    fun anExplicitTarget_replacesTheDefaultOfTheSameCard() = runTest {
        val created = create(
            request(
                name = "151",
                kind = "set",
                setId = SET_151,
                targets = listOf(target(EEVEE, 3, "low"))
            )
        )

        val eevee = created.targets.filter { it.card.name == "Eevee" }
        assertEquals(1, eevee.size)
        assertEquals(3, eevee.single().targetQuantity)
        assertEquals("low", eevee.single().priority)
    }

    @Test
    fun theMissingCards_areMergedAcrossGoals() = runTest {
        own(EEVEE)
        create(
            request(
                name = "G1",
                targets = listOf(target(EEVEE, 3, "low"), target(PIKACHU, 1, "low"))
            )
        )
        create(request(name = "G2", targets = listOf(target(EEVEE, 2, "high"))))

        val missing = api.missingCards().body()!!.items

        assertEquals(listOf("Eevee", "Pikachu"), missing.map { it.card.name })
        assertEquals(2, missing[0].missing)
        assertEquals("high", missing[0].priority)
        assertEquals(2, missing[0].goalCount)
    }

    @Test
    fun theListIsSortedByName() = runTest {
        create(request(name = "banana"))
        create(request(name = "Apple"))

        assertEquals(listOf("Apple", "banana"), api.listGoals().body()!!.items.map { it.name })
    }

    private suspend fun assertRefused(request: GoalCreateRequestDto) {
        assertEquals(400, api.createGoal(request).code())
        // A refused request changes nothing.
        assertTrue(api.listGoals().body()!!.items.isEmpty())
    }

    @Test
    fun invalidGoals_areRefused_andNothingIsCreated() = runTest {
        assertRefused(request(name = ""))
        assertRefused(request(name = "a".repeat(101)))
        assertRefused(request(kind = "bundle"))
        assertRefused(request(kind = "set"))
        assertRefused(request(kind = "set", setId = "nowhere"))
        assertRefused(request(kind = "set", setId = "unsupported"))
        assertRefused(request(priority = "urgent"))
        assertRefused(request(targets = listOf(target("unknown"))))
        assertRefused(request(targets = listOf(target(EEVEE, 0))))
        assertRefused(request(targets = listOf(target(EEVEE, -2))))
        assertRefused(request(targets = listOf(target(EEVEE, 1, "urgent"))))
    }

    @Test
    fun aDuplicateCard_isRefused_notMerged() = runTest {
        val response = api.createGoal(request(targets = listOf(target(EEVEE, 1), target(EEVEE, 2))))

        assertEquals(400, response.code())
        assertTrue(response.errorBody()!!.string().contains("targets[1].cardId"))
        assertTrue(api.listGoals().body()!!.items.isEmpty())
    }

    @Test
    fun update_replacesTheNameAndTheTargets() = runTest {
        val created = create(request(targets = listOf(target(EEVEE))))

        val updated = api.updateGoal(
            created.id,
            GoalUpdateRequestDto(" Renamed ", listOf(target(PIKACHU, 4)))
        ).body()!!

        assertEquals("Renamed", updated.name)
        assertEquals(listOf("Pikachu"), updated.targets.map { it.card.name })
        assertEquals("Renamed", api.listGoals().body()!!.items.single().name)
    }

    @Test
    fun anInvalidUpdate_changesNothing_andAnUnknownGoalIsNotFound() = runTest {
        val created = create(request(targets = listOf(target(EEVEE))))

        val refused = api.updateGoal(created.id, GoalUpdateRequestDto("", emptyList()))
        val duplicate = api.updateGoal(
            created.id,
            GoalUpdateRequestDto("n", listOf(target(EEVEE), target(EEVEE)))
        )
        val missing = api.updateGoal("nope", GoalUpdateRequestDto("n", emptyList()))

        assertEquals(400, refused.code())
        assertEquals(400, duplicate.code())
        assertEquals(404, missing.code())
        val kept = api.getGoal(created.id).body()!!
        assertEquals("Ma wishlist", kept.name)
        assertEquals(1, kept.targets.size)
    }

    @Test
    fun delete_removesTheGoal_withoutTouchingTheInventory() = runTest {
        own(EEVEE, quantity = 3)
        val created = create(request(targets = listOf(target(EEVEE))))
        val other = create(request(name = "Other", targets = listOf(target(EEVEE))))

        val deleted = api.deleteGoal(created.id)

        assertEquals(created.id, deleted.body()!!.id)
        assertEquals(listOf(other.id), api.listGoals().body()!!.items.map { it.id })
        assertEquals(3, inventory.listItems(1, 50).body()!!.items.single().quantity)
        assertEquals(404, api.deleteGoal(created.id).code())
        assertEquals(404, api.getGoal(created.id).code())
    }

    @Test
    fun theFailureScenarios_areNamedByTheGoalName() = runTest {
        assertEquals(500, api.createGoal(request(name = "ServerError")).code())
        assertEquals(429, api.createGoal(request(name = " TooMany ")).code())
        assertEquals(401, api.createGoal(request(name = "unauthorized")).code())
        try {
            api.createGoal(request(name = "OFFLINE"))
            fail("expected an IOException")
        } catch (expected: IOException) {
            assertNotNull(expected.message)
        }
        val created = create(request())
        assertEquals(
            500,
            api.updateGoal(created.id, GoalUpdateRequestDto("servererror", emptyList())).code()
        )
        assertTrue(api.listGoals().body()!!.items.size == 1)
    }

    @Test
    fun theSeed_showsTheGoalsOfTheMockUp() = runTest {
        val seeded = TestServer()
        seeded.signIn()
        val goals = MockGoalsApi(seeded.json, seeded.server, 0)

        val items = goals.listGoals().body()!!.items

        assertEquals(listOf("Extension 151", "Famille Évoli"), items.map { it.name })
        assertEquals(6, items[1].progress!!.completed)
        assertEquals(9, items[1].progress!!.total)
        val missing = goals.missingCards().body()!!.items
        assertEquals(listOf("high", "high"), missing.take(2).map { it.priority })
        assertEquals("low", missing.last().priority)
        seeded.signIn(MockSeed.ADMIN_ID)
        assertTrue(goals.listGoals().body()!!.items.isEmpty())
    }

    private companion object {
        const val SET_151 = "sv3pt5"
        const val EEVEE = "sv3pt5-133"
        const val PIKACHU = "sv3pt5-25"
        const val CHARIZARD = "sv3pt5-199"

        // Bulbasaur, Charmander, Squirtle, Pikachu, Eevee, Vaporeon, Jolteon, Flareon, Mew ex, Energy Sticker.
        const val BASE_151 = 10
    }

    @Test
    fun theProgress_givesTheCopiesTheScreenShows() = runTest {
        own(EEVEE, quantity = 1)
        val created = create(request(targets = listOf(target(EEVEE, 3), target(PIKACHU, 2))))

        assertEquals(GoalProgressDto(0, 2, acquired = 1, target = 5, missing = 4), created.progress)
        own(PIKACHU, quantity = 5)
        assertEquals(
            GoalProgressDto(1, 2, acquired = 3, target = 5, missing = 2),
            api.listGoals().body()!!.items.single().progress
        )
    }

    @Test
    fun aCompletedGoal_isReported_afterTheInventoryChanged() = runTest {
        val created = create(request(targets = listOf(target(EEVEE, 2))))
        assertEquals(0, created.progress!!.completed)

        own(EEVEE, quantity = 2)

        val progress = api.listGoals().body()!!.items.single().progress!!
        assertEquals(progress.total, progress.completed)
        assertEquals(0, progress.missing)
    }

    @Test
    fun theSecretCards_ofASetGoal_haveTheirOwnProgress() = runTest {
        own(CHARIZARD, "holo")
        val created = create(
            request(
                name = "151",
                kind = "set",
                setId = SET_151,
                targets = listOf(target(CHARIZARD))
            )
        )

        assertEquals(
            GoalProgressDto(1, 1, acquired = 1, target = 1, missing = 0),
            created.secretProgress
        )
        assertEquals(0, created.progress!!.completed)
        assertEquals(created.secretProgress, api.listGoals().body()!!.items.single().secretProgress)
    }

    @Test
    fun aGoalWithoutSecretCards_hasNoSecretProgress() = runTest {
        val created = create(request(targets = listOf(target(EEVEE))))

        assertNull(created.secretProgress)
    }
}
