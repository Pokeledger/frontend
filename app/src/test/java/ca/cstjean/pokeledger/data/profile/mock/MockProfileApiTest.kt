package ca.cstjean.pokeledger.data.profile.mock

import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.MockSocialSeed
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.profile.ProfileRepositoryImpl
import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileRules
import ca.cstjean.pokeledger.domain.profile.ProfileSaveResult
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.profile.PublicProfileResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class MockProfileApiTest {
    private val testServer = TestServer()
    private val repository = ProfileRepositoryImpl(
        MockProfileApi(testServer.json, testServer.server, latencyMillis = 0),
        ApiCaller(testServer.json)
    )

    @Test
    fun ashStartsPrivate_thenSavesVisibilityAndContact() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        val start = OwnProfile(MockSeed.ASH_ID, "Ash_Ketchum", ProfileVisibility.PRIVATE, null, 0)
        val saved = start.copy(
            visibility = ProfileVisibility.PUBLIC,
            contactMessage = "Discord : ash",
            revision = 1
        )

        assertEquals(ProfileLoadResult.Success(start), repository.load())
        assertEquals(
            ProfileSaveResult.Success(saved),
            repository.save(
                ProfileDraft(ProfileVisibility.PUBLIC, "Discord : ash"),
                expectedRevision = 0
            )
        )
        assertEquals(ProfileLoadResult.Success(saved), repository.load())
    }

    @Test
    fun aSaveWithAnOldRevisionIsAConflict_andChangesNothing() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        repository.save(ProfileDraft(ProfileVisibility.PUBLIC, "first"), 0)

        assertEquals(
            ProfileSaveResult.Conflict,
            repository.save(ProfileDraft(ProfileVisibility.PRIVATE, "second"), 0)
        )
        val current = (repository.load() as ProfileLoadResult.Success).profile
        assertEquals("first", current.contactMessage)
    }

    @Test
    fun aContactAboveTheLimitIsRefused() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        val tooLong = "a".repeat(ProfileRules.CONTACT_MESSAGE_MAX_LENGTH + 1)

        assertEquals(
            ProfileSaveResult.Rejected,
            repository.save(ProfileDraft(ProfileVisibility.PRIVATE, tooLong), 0)
        )
    }

    @Test
    fun scenarioAccountsFailAsDocumented() = runTest {
        testServer.signIn(MockProfileScenarios.OFFLINE_ID)
        assertEquals(ProfileLoadResult.NetworkError, repository.load())

        testServer.signIn(MockProfileScenarios.SERVER_ERROR_ID)
        assertEquals(ProfileLoadResult.ServerError, repository.load())

        testServer.signIn(MockProfileScenarios.REFUSED_ID)
        assertEquals(
            ProfileSaveResult.Rejected,
            repository.save(ProfileDraft(ProfileVisibility.PUBLIC, ""), 0)
        )
    }

    @Test
    fun otherProfiles_publicOrFriendOnly() = runTest {
        testServer.signIn(MockSeed.ASH_ID)
        assertEquals(
            PublicProfileResult.Success(
                PublicProfile(MockSocialSeed.ONDINE_ID, "Ondine", ProfileVisibility.PUBLIC)
            ),
            repository.profile(MockSocialSeed.ONDINE_ID)
        )
        // Pierre is private, and a friend of Ash.
        assertEquals(
            PublicProfileResult.Success(
                PublicProfile(MockSocialSeed.PIERRE_ID, "Pierre", ProfileVisibility.PRIVATE)
            ),
            repository.profile(MockSocialSeed.PIERRE_ID)
        )
        assertEquals(PublicProfileResult.NotFound, repository.profile("unknown"))

        // Ondine is not a friend of Ash, whose profile is private.
        testServer.signIn(MockSocialSeed.ONDINE_ID)
        assertEquals(PublicProfileResult.NotFound, repository.profile(MockSeed.ASH_ID))
        assertEquals(PublicProfileResult.NotFound, repository.profile(MockSocialSeed.PIERRE_ID))
    }
}
