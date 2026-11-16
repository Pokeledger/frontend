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

    /** A possession from an older version; production no longer creates personal cards. */
    suspend fun legacyCard(
        name: String,
        finish: String = "normal",
        quantity: Int = 1
    ): ca.cstjean.pokeledger.data.inventory.remote.PossessionDto {
        val card = ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto(
            id = "legacy-$name",
            name = name,
            number = "1",
            isLocal = true,
            availableFinishes = listOf("normal", "holo", "reverse")
        )
        val id = "possession-${card.id}"
        server.asUser {
            it.localCards += card
            it.possessions += StoredPossession(id, card.id, finish, quantity)
        }
        return ca.cstjean.pokeledger.data.inventory.remote.PossessionDto(
            id,
            card,
            finish,
            quantity,
            quantity - 1
        )
    }

    companion object {
        /** The accounts of the seed, without any inventory or goal. */
        fun emptySeed(): MockState = MockSeed.initialState().also { it.users.clear() }
    }
}
