package ca.cstjean.pokeledger.data.goals

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.goals.mock.MockGoalsApi
import ca.cstjean.pokeledger.data.goals.remote.GoalCreateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalDto
import ca.cstjean.pokeledger.data.goals.remote.GoalUpdateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.LocalCardRequestDto
import ca.cstjean.pokeledger.di.NetworkModule
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The simulated goals service applies the rules of goals-contract.md, and refuses what the server would. */
class MockGoalsApiTest {
    private val json = NetworkModule.json()
    private val inventory = MockInventoryApi(json, latencyMillis = 0)
    private val api = MockGoalsApi(json, inventory, latencyMillis = 0)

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

    @Test
    fun theDefaultLatencyConstructorExists() {
        MockGoalsApi(json, inventory)
    }

    @Test
    fun atTheStart_thereIsNoGoal() = runTest {
        assertTrue(api.listGoals().body()!!.items.isEmpty())
    }

    @Test
    fun theExtensions_leaveOutTheScenarioSet() = runTest {
        val ids = api.setOptions().body()!!.items.map { it.id }

        assertEquals(listOf("151", "prismatic-evolutions", "scarlet-violet"), ids)
        assertEquals("Prismatic Evolutions", api.setOptions().body()!!.items[1].name)
    }

    @Test
    fun aWishlist_keepsItsTargets_withoutCreatingAPossession() = runTest {
        val created = create(
            request(
                targets = listOf(target("mock-card-eevee", 3, "low"), target("mock-card-pikachu"))
            )
        )

        assertEquals(listOf("Eevee", "Pikachu"), created.targets.map { it.card.name })
        assertEquals(3, created.targets[0].targetQuantity)
        assertEquals("low", created.targets[0].priority)
        assertTrue(created.targets.all { it.owned == 0 })
        // RM-GOL-04: wanting a card never adds it to the inventory.
        assertEquals(0, inventory.listItems(1, 50).body()!!.total)
    }

    @Test
    fun aGoalWithNoCard_isValid() = runTest {
        val created = create(request(kind = "custom"))

        assertTrue(created.targets.isEmpty())
        assertEquals(1, api.listGoals().body()!!.items.size)
    }

    @Test
    fun theOwnedQuantity_isTheTotalOfEveryFinish_andFollowsTheInventory() = runTest {
        inventory.addItem(AddItemRequestDto("mock-card-eevee", "normal", 1))
        inventory.addItem(AddItemRequestDto("mock-card-eevee", "holo", 2))
        val created = create(request(targets = listOf(target("mock-card-eevee", 5))))

        assertEquals(3, created.targets.single().owned)
        inventory.addItem(AddItemRequestDto("mock-card-eevee", "holo", 4))
        assertEquals(7, api.getGoal(created.id).body()!!.targets.single().owned)
    }

    @Test
    fun theSameCard_inTwoGoals_isCountedIndependentlyWithoutReservation() = runTest {
        inventory.addItem(AddItemRequestDto("mock-card-eevee", "normal", 3))
        val first = create(request(name = "G1", targets = listOf(target("mock-card-eevee", 2))))
        val second = create(request(name = "G2", targets = listOf(target("mock-card-eevee", 4))))

        assertEquals(3, first.targets.single().owned)
        assertEquals(3, second.targets.single().owned)
        assertEquals(3, inventory.listItems(1, 50).body()!!.items.single().quantity)
    }

    @Test
    fun theOwnedQuantity_isReadFromEveryInventoryPage() = runTest {
        repeat(LOCAL_CARDS) { index ->
            val name = "%04d".format(index)
            val card = inventory.createLocalCard(
                LocalCardRequestDto(
                    name = name,
                    category = "pokemon",
                    verificationId = MockCatalogData.verificationIdFor(name)
                )
            ).body()!!
            inventory.addItem(AddItemRequestDto(card.id, "normal", 1))
        }
        // Digits sort first: Eevee is on the second page of the inventory.
        inventory.addItem(AddItemRequestDto("mock-card-eevee", "normal", 2))

        val created = create(request(targets = listOf(target("mock-card-eevee", 5))))

        assertEquals(2, created.targets.single().owned)
    }

    @Test
    fun anExtensionGoal_startsWithTheBaseCards_andLeavesTheSecretOnesOut() = runTest {
        val created = create(request(name = "151", kind = "set", setId = "151", priority = "low"))

        assertEquals("151", created.setName)
        assertEquals(6, created.targets.size)
        assertTrue(created.targets.all { it.priority == "low" && it.targetQuantity == 1 })
        assertTrue(created.targets.none { it.isSecret })
        assertFalse(created.targets.any { it.card.name == "Charizard ex" })
        assertEquals(6, api.listGoals().body()!!.items.single().targetCount)
    }

    @Test
    fun aSecretCard_isAddedOnlyWhenAskedFor_andIsFlagged() = runTest {
        val created = create(
            request(
                name = "151",
                kind = "set",
                setId = "151",
                targets = listOf(target("mock-card-charizard", 1, "high"))
            )
        )

        assertEquals(7, created.targets.size)
        assertEquals(
            listOf("Charizard ex"),
            created.targets.filter {
                it.isSecret
            }.map { it.card.name }
        )
    }

    @Test
    fun anExplicitTarget_replacesTheDefaultOfTheSameCard() = runTest {
        val created = create(
            request(
                name = "151",
                kind = "set",
                setId = "151",
                targets = listOf(target("mock-card-eevee", 3, "low"))
            )
        )

        val eevee = created.targets.filter { it.card.name == "Eevee" }
        assertEquals(1, eevee.size)
        assertEquals(3, eevee.single().targetQuantity)
        assertEquals("low", eevee.single().priority)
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
        assertRefused(request(priority = "urgent"))
        assertRefused(request(targets = listOf(target("unknown"))))
        assertRefused(request(targets = listOf(target("mock-card-eevee", 0))))
        assertRefused(request(targets = listOf(target("mock-card-eevee", -2))))
        assertRefused(request(targets = listOf(target("mock-card-eevee", 1, "urgent"))))
    }

    @Test
    fun aDuplicateCard_isRefused_notMerged() = runTest {
        val response = api.createGoal(
            request(targets = listOf(target("mock-card-eevee", 1), target("mock-card-eevee", 2)))
        )

        assertEquals(400, response.code())
        assertTrue(response.errorBody()!!.string().contains("targets[1].cardId"))
        assertTrue(api.listGoals().body()!!.items.isEmpty())
    }

    @Test
    fun update_replacesTheNameAndTheTargets() = runTest {
        val created = create(request(targets = listOf(target("mock-card-eevee"))))

        val updated = api.updateGoal(
            created.id,
            GoalUpdateRequestDto(" Renamed ", listOf(target("mock-card-pikachu", 4)))
        ).body()!!

        assertEquals("Renamed", updated.name)
        assertEquals(listOf("Pikachu"), updated.targets.map { it.card.name })
        assertEquals("Renamed", api.listGoals().body()!!.items.single().name)
    }

    @Test
    fun anInvalidUpdate_changesNothing_andAnUnknownGoalIsNotFound() = runTest {
        val created = create(request(targets = listOf(target("mock-card-eevee"))))

        val refused = api.updateGoal(created.id, GoalUpdateRequestDto("", emptyList()))
        val duplicate = api.updateGoal(
            created.id,
            GoalUpdateRequestDto("n", listOf(target("mock-card-eevee"), target("mock-card-eevee")))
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
        inventory.addItem(AddItemRequestDto("mock-card-eevee", "normal", 3))
        val created = create(request(targets = listOf(target("mock-card-eevee"))))
        val other = create(request(name = "Other", targets = listOf(target("mock-card-eevee"))))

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

    private companion object {
        // More possessions than one inventory page (50).
        const val LOCAL_CARDS = 55
    }
}
