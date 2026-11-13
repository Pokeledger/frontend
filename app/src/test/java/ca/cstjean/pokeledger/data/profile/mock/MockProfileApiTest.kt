package ca.cstjean.pokeledger.data.profile.mock

import ca.cstjean.pokeledger.data.common.mock.InMemoryMockStorage
import ca.cstjean.pokeledger.data.common.mock.MockIdentity
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.TEST_TOKEN
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.profile.ProfileRepositoryImpl
import ca.cstjean.pokeledger.domain.profile.Profile
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileSaveResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class MockProfileApiTest {
    private val testServer = TestServer()
    private val api = MockProfileApi(testServer.json, testServer.server, latencyMillis = 0)
    private val repository = ProfileRepositoryImpl(api)

    @Test
    fun ashCanEditAndReloadTheProfile() = runTest {
        testServer.signIn(MockSeed.ASH_ID)

        assertEquals(
            ProfileLoadResult.Success(
                Profile(
                    email = "ash@pokeledger.test",
                    username = "Ash_Ketchum",
                    displayName = "Ash Ketchum",
                    bio = "Trainer from Pallet Town."
                )
            ),
            repository.load()
        )
        assertEquals(
            ProfileSaveResult.Success(
                Profile("ash@pokeledger.test", "Ash_Ketchum", "Ash", "Trainer")
            ),
            repository.save(ProfileDraft("Ash", "Trainer"))
        )
        assertEquals(
            ProfileLoadResult.Success(
                Profile("ash@pokeledger.test", "Ash_Ketchum", "Ash", "Trainer")
            ),
            repository.load()
        )
    }

    @Test
    fun aNewAccountStartsWithAnEmptyProfile() = runTest {
        val account = MockSeed.account(
            "new-user",
            "new@example.com",
            "new_user",
            "Pikachu25",
            "user"
        )
        val state = MockSeed.initialState().apply {
            accounts += account
            sessions[TEST_TOKEN] = account.id
        }
        val signedInServer = TestServer(seed = { state })
        val newRepository = ProfileRepositoryImpl(
            MockProfileApi(signedInServer.json, signedInServer.server, latencyMillis = 0)
        )
        assertEquals(
            ProfileLoadResult.Success(Profile("new@example.com", "new_user", null, null)),
            newRepository.load()
        )
    }

    @Test
    fun mockedNetworkServerAndRefusalResponsesStayDistinct() = runTest {
        val expected = listOf(
            MockProfileScenarios.OFFLINE_EMAIL to ProfileLoadResult.NetworkError,
            MockProfileScenarios.SERVER_ERROR_EMAIL to ProfileLoadResult.ServerError
        )
        expected.forEach { (email, result) ->
            val account = MockSeed.initialState().accounts.first { it.email == email }
            val scenarioServer = TestServer(seed = {
                MockSeed.initialState().apply { sessions[TEST_TOKEN] = account.id }
            })
            assertEquals(
                result,
                ProfileRepositoryImpl(
                    MockProfileApi(scenarioServer.json, scenarioServer.server, latencyMillis = 0)
                ).load()
            )
        }
        val refusedAccount = MockSeed.initialState().accounts.first {
            it.email == MockProfileScenarios.REFUSED_EMAIL
        }
        val refusedServer = TestServer(seed = {
            MockSeed.initialState().apply { sessions[TEST_TOKEN] = refusedAccount.id }
        })
        assertEquals(
            ProfileSaveResult.Rejected,
            ProfileRepositoryImpl(
                MockProfileApi(refusedServer.json, refusedServer.server, latencyMillis = 0)
            ).save(ProfileDraft("New", "Bio"))
        )
    }

    @Test
    fun aRealAuthAccountGetsASimulatedProfileWithoutEmail() = runTest {
        val json = testServer.json
        val storage = InMemoryMockStorage()
        val identity = { MockIdentity.Remote("real-1", "session", "misty") }
        val remoteRepository = ProfileRepositoryImpl(
            MockProfileApi(json, MockServer(json, storage, identity), latencyMillis = 0)
        )

        assertEquals(
            ProfileLoadResult.Success(Profile(null, "misty", null, null)),
            remoteRepository.load()
        )
        assertEquals(
            ProfileSaveResult.Success(Profile(null, "misty", "Misty", "Cerulean")),
            remoteRepository.save(ProfileDraft("Misty", "Cerulean"))
        )
        val reopened = ProfileRepositoryImpl(
            MockProfileApi(json, MockServer(json, storage, identity), latencyMillis = 0)
        )
        assertEquals(
            ProfileLoadResult.Success(Profile(null, "misty", "Misty", "Cerulean")),
            reopened.load()
        )
    }

    @Test
    fun withoutASessionTheProfileIsRefused() = runTest {
        testServer.token = null

        assertEquals(ProfileLoadResult.SessionExpired, repository.load())
    }
}
