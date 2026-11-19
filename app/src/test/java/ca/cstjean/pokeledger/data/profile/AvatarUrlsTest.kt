package ca.cstjean.pokeledger.data.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Core's relative `avatarUrl` is resolved against its base URL. */
class AvatarUrlsTest {
    private val avatar = "profiles/avatars/0b7e7c1e-4f7a-4d2b-9a43-1f0f4c2b8a10"

    @Test
    fun aRelativeCorePathIsResolvedUnderTheBaseUrlOfCore() {
        assertEquals(
            "http://10.0.2.2:3000/$avatar",
            resolveAvatarUrl(avatar, "http://10.0.2.2:3000/")
        )
        assertEquals(
            "https://api.example/v1/$avatar",
            resolveAvatarUrl(" $avatar ", "https://api.example/v1/")
        )
    }

    @Test
    fun anAbsoluteUrlIsKept_andAnythingElseGivesNoAvatar() {
        val simulated = "https://photos.pokeledger.test/avatar.jpg"
        assertEquals(simulated, resolveAvatarUrl(simulated, "http://10.0.2.2:3000/"))
        assertNull(resolveAvatarUrl(null, "http://10.0.2.2:3000/"))
        assertNull(resolveAvatarUrl("  ", "http://10.0.2.2:3000/"))
        assertNull(resolveAvatarUrl(avatar, "not a url"))
        assertNull(resolveAvatarUrl("file:///missing.png", "http://10.0.2.2:3000/"))
    }
}
