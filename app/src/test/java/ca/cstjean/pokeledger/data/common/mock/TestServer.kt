package ca.cstjean.pokeledger.data.common.mock

import kotlinx.serialization.json.Json

/** Token a test session is opened with by [TestServer.signIn]. */
const val TEST_TOKEN = "test-token"

/**
 * A simulated server kept in memory, for tests. Requests carry [token] as their session; [signIn] opens
 * it for an account. [seed] is the first state (the real seed by default).
 */
class TestServer(
    seed: () -> MockState = MockSeed::initialState,
    val storage: InMemoryMockStorage = InMemoryMockStorage()
) {
    var token: String? = TEST_TOKEN
    val json = Json { ignoreUnknownKeys = true }
    val server = MockServer(json, storage, { token?.let { MockIdentity.Simulated(it) } }, seed)

    suspend fun signIn(userId: String = MockSeed.ASH_ID) {
        server.transaction { it.sessions[TEST_TOKEN] = userId }
    }

    companion object {
        /** The accounts of the seed, without any inventory or goal. */
        fun emptySeed(): MockState = MockSeed.initialState().also { it.users.clear() }
    }
}
