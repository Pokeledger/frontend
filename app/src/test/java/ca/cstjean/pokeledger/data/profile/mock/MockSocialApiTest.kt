package ca.cstjean.pokeledger.data.profile.mock

import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.MockSocialSeed
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.inventory.mock.InMemoryMockPhotoFiles
import ca.cstjean.pokeledger.data.profile.remote.SharedBinderDto
import ca.cstjean.pokeledger.data.profile.remote.UpdateProfileDto
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MockSocialApiTest {
    private val server = TestServer()
    private val files = InMemoryMockPhotoFiles()
    private val api = MockSocialApi(server.json, server.server, files)
    private val profiles = MockProfileApi(server.json, server.server, 0)

    @Test
    fun searchMatchesOnlyUsername_ignoringCase_andReturnsChangedDisplayName() = runTest {
        server.signIn(MockSocialSeed.ONDINE_ID)
        profiles.updateMe(UpdateProfileDto("public", null, 0, "La collection bleue"))
        server.signIn()
        val people = checkNotNull(api.search("OND", 1, 30).body()).items
        assertEquals(1, people.size)
        assertEquals("La collection bleue", people.single().profile.displayName)
        assertEquals("Ondine", people.single().profile.username)
        assertTrue(checkNotNull(api.search("collection", 1, 30).body()).items.isEmpty())
    }

    @Test
    fun privateIdentityIsSearchable_butBindersRequireFriendship() = runTest {
        server.signIn(MockSocialSeed.ONDINE_ID)
        val person = checkNotNull(api.search("Pierre", 1, 30).body()).items.single()
        assertFalse(person.canView)
        assertEquals(404, api.binders(person.profile.id, 1, 30).code())
        server.signIn(MockSeed.ASH_ID)
        assertEquals(200, api.binders(person.profile.id, 1, 30).code())
    }

    @Test
    fun removingFriendshipRevokesEveryPageAndDetail() = runTest {
        server.signIn()
        val binder = checkNotNull(
            api.binders(MockSocialSeed.PIERRE_ID, 1, 30).body()
        ).items.single()
        assertEquals(200, api.binder(MockSocialSeed.PIERRE_ID, binder.id, 1, 30).code())
        server.server.transaction { it.social.friendRequests.clear() }
        assertEquals(404, api.binders(MockSocialSeed.PIERRE_ID, 2, 30).code())
        assertEquals(404, api.binder(MockSocialSeed.PIERRE_ID, binder.id, 1, 30).code())
    }

    @Test
    fun publicBinderProjectionCarriesPhotoButNoStockOrPossessionId() = runTest {
        server.signIn()
        server.server.transaction { state ->
            val data = checkNotNull(state.users[MockSocialSeed.ONDINE_ID])
            data.possessions[0] = data.possessions[0].copy(photo = "sample.jpg", quantity = 42)
        }
        val binder = checkNotNull(
            api.binders(MockSocialSeed.ONDINE_ID, 1, 30).body()
        ).items.single()
        val first = checkNotNull(api.binder(MockSocialSeed.ONDINE_ID, binder.id, 1, 1).body())
        val second = checkNotNull(api.binder(MockSocialSeed.ONDINE_ID, binder.id, 2, 1).body())
        assertEquals(2, first.total)
        assertEquals("https://photos.pokeledger.invalid/sample.jpg", first.items.single().photoUrl)
        assertFalse(first.items.single().id == second.items.single().id)
        val json = server.json.encodeToString(
            SharedBinderDto.serializer(),
            first
        )
        assertFalse(json.contains("quantity"))
        assertFalse(json.contains("possessionId"))
        assertEquals(404, api.binder(MockSocialSeed.REGIS_ID, binder.id, 1, 30).code())
    }

    @Test
    fun avatarChecksRevisionAndCanBeRemoved() = runTest {
        server.signIn()
        val part = MultipartBody.Part.createFormData(
            "photo",
            "avatar.jpg",
            byteArrayOf(1, 2, 3).toRequestBody("image/jpeg".toMediaType())
        )
        val saved = checkNotNull(api.avatar(part, "0".toRequestBody()).body())
        assertNotNull(saved.avatarUrl)
        assertEquals(1, saved.revision)
        assertEquals(409, api.removeAvatar(0).code())
        assertEquals(null, checkNotNull(api.removeAvatar(1).body()).avatarUrl)
    }

    @Test
    fun noSessionCannotSearchOrReadBinders() = runTest {
        server.token = null
        assertEquals(401, api.search("ondine", 1, 30).code())
        assertEquals(401, api.binders(MockSocialSeed.ONDINE_ID, 1, 30).code())
    }

    @Test
    fun searchReportsFriendAndBothPendingDirections() = runTest {
        server.signIn()
        assertEquals(
            "friend",
            checkNotNull(api.search("Pierre", 1, 30).body()).items.single().relationship
        )
        assertEquals(
            "incoming",
            checkNotNull(api.search("Regis", 1, 30).body()).items.single().relationship
        )
        server.signIn(MockSocialSeed.REGIS_ID)
        assertEquals(
            "outgoing",
            checkNotNull(api.search("Ash", 1, 30).body()).items.single().relationship
        )
        assertTrue(checkNotNull(api.search(" ", 1, 30).body()).items.isEmpty())
    }

    @Test
    fun invalidAvatarAndStaleUploadLeaveProfileUntouched() = runTest {
        server.signIn()
        val invalid = MultipartBody.Part.createFormData(
            "photo",
            "avatar.txt",
            "text".toRequestBody("text/plain".toMediaType())
        )
        assertEquals(409, api.avatar(invalid, "99".toRequestBody()).code())
        assertEquals(400, api.avatar(invalid, "0".toRequestBody()).code())
        assertEquals(0, checkNotNull(profiles.me().body()).revision)
        assertEquals(null, checkNotNull(profiles.me().body()).avatarUrl)
    }

    @Test
    fun displayNameLimitsDoNotChangeUsername() = runTest {
        server.signIn()
        assertEquals(400, profiles.updateMe(UpdateProfileDto("private", null, 0, " ")).code())
        assertEquals(
            400,
            profiles.updateMe(UpdateProfileDto("private", null, 0, "x".repeat(21))).code()
        )
        val saved =
            checkNotNull(
                profiles.updateMe(UpdateProfileDto("private", null, 0, "Évoli et moi")).body()
            )
        assertEquals("Évoli et moi", saved.displayName)
        assertEquals("Ash_Ketchum", saved.username)
    }
}
