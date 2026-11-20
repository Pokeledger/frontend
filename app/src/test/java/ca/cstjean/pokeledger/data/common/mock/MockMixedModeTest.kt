package ca.cstjean.pokeledger.data.common.mock

import ca.cstjean.pokeledger.data.goals.mock.MockGoalsApi
import ca.cstjean.pokeledger.data.goals.remote.GoalCreateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalProgressDto
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.domain.auth.FakeSessionStore
import ca.cstjean.pokeledger.domain.auth.MutableClock
import ca.cstjean.pokeledger.domain.auth.SessionManager
import ca.cstjean.pokeledger.domain.auth.testSession
import ca.cstjean.pokeledger.ui.register.FakeAuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Real Auth identities can use simulated Core without creating simulated sessions. */
class MockMixedModeTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val manager =
        SessionManager(
            FakeSessionStore(),
            FakeAuthRepository(),
            MutableClock(),
            Dispatchers.Unconfined
        )

    private fun server(
        mockAuth: Boolean = false,
        storage: InMemoryMockStorage = InMemoryMockStorage()
    ) = MockServer(json, storage, SessionMockIdentitySource({ manager }, mockAuth))

    private fun inventory(server: MockServer) = MockInventoryApi(json, server, latencyMillis = 0)

    private fun goals(server: MockServer) = MockGoalsApi(json, server, latencyMillis = 0)

    private suspend fun signIn(userId: String = "remote-user", token: String = "remote-token") {
        val session = testSession(token)
        manager.start(session.copy(user = session.user.copy(id = userId)))
    }

    @Test
    fun realAuth_canAddCardsAndCompleteASimulatedGoal() = runTest {
        val server = server()
        val inventory = inventory(server)
        val goals = goals(server)
        signIn()

        val goal = goals.createGoal(
            GoalCreateRequestDto(
                name = "Eevee",
                kind = "wishlist",
                defaultPriority = "medium",
                targets = listOf(TargetRequestDto("sv3pt5-133", 2, "high"))
            )
        )
        assertEquals(201, goal.code())
        assertEquals(201, inventory.addItem(AddItemRequestDto("sv3pt5-133", "holo", 2)).code())
        assertEquals(2, inventory.listItems(1, 10).body()!!.items.single().quantity)
        assertEquals(
            GoalProgressDto(1, 1, 2, 2, 0),
            goals.listGoals().body()!!.items.single().progress
        )
        assertEquals(2, goals.getGoal(goal.body()!!.id).body()!!.targets.single().owned)
        assertTrue(goals.missingCards().body()!!.items.isEmpty())
    }

    @Test
    fun realAccounts_areIsolatedAndKeepTheirDataAcrossTokensAndRestarts() = runTest {
        val storage = InMemoryMockStorage()
        val server = server(storage = storage)
        val inventory = inventory(server)
        // A real account with the same id as seeded Ash must start empty.
        signIn(MockSeed.ASH_ID)
        assertEquals(0, inventory.listItems(1, 10).body()!!.total)
        inventory.addItem(AddItemRequestDto("sv3pt5-133", "normal", 2))
        goals(server).createGoal(
            GoalCreateRequestDto(
                "My goal",
                "custom",
                defaultPriority = "low",
                targets = emptyList()
            )
        )

        signIn("other-user", "other-token")
        assertEquals(0, inventory.listItems(1, 10).body()!!.total)
        assertTrue(goals(server).listGoals().body()!!.items.isEmpty())
        signIn(MockSeed.ASH_ID, "new-token")
        val restarted = server(storage = storage)
        assertEquals(2, inventory(restarted).listItems(1, 10).body()!!.items.single().quantity)
        assertEquals("My goal", goals(restarted).listGoals().body()!!.items.single().name)
        assertTrue(restarted.transaction { it.sessions.isEmpty() })
        assertFalse(storage.read()!!.contains("new-token"))
        assertFalse(storage.read()!!.contains("remote-token"))
    }

    @Test
    fun realAuth_withoutAnActiveSession_cannotReadOrWriteSimulatedCore() = runTest {
        val server = server()
        assertEquals(401, inventory(server).listItems(1, 10).code())
        signIn()
        manager.signOut()

        assertEquals(401, inventory(server).listItems(1, 10).code())
        val addition = AddItemRequestDto("sv3pt5-133", "holo", 1)
        assertEquals(401, inventory(server).addItem(addition).code())
        assertEquals(401, goals(server).listGoals().code())
    }

    @Test
    fun simulatedAuth_stillRequiresAKnownUnrevokedToken() = runTest {
        val server = server(mockAuth = true)
        assertEquals(401, inventory(server).listItems(1, 10).code())
        signIn(MockSeed.ASH_ID)
        assertEquals(401, inventory(server).listItems(1, 10).code())

        server.transaction { it.sessions["remote-token"] = MockSeed.ASH_ID }
        assertEquals(200, inventory(server).listItems(1, 10).code())
        server.transaction { it.sessions.clear() }
        assertEquals(401, inventory(server).listItems(1, 10).code())
        assertEquals(401, goals(server).listGoals().code())
    }
}
