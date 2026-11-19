package ca.cstjean.pokeledger.ui.common

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.inventory.remote.PrivatePhotoInterceptor
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A refused avatar of Core (401, 404) falls back to the initial, without a crash. */
@OptIn(DelicateCoilApi::class)
@RunWith(AndroidJUnit4::class)
class ProfileAvatarTest {
    @get:Rule
    val compose = createComposeRule()

    private val core = MockWebServer()

    @Before
    fun setUp() {
        core.start()
        val base = core.url("/").toString()
        // The application's loader is replaced for this test's server only, then forgotten.
        SingletonImageLoader.setUnsafe { context ->
            ImageLoader.Builder(context).components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = {
                            OkHttpClient.Builder()
                                .addInterceptor(PrivatePhotoInterceptor(base) { "token" })
                                .build()
                        }
                    )
                )
            }.build()
        }
    }

    @After
    fun tearDown() {
        SingletonImageLoader.reset()
        core.close()
    }

    private fun showAvatarAnswered(status: Int) {
        core.enqueue(MockResponse.Builder().code(status).body("""{"code":"ERROR"}""").build())
        val base = core.url("/").toString()
        compose.setContent {
            PokeLedgerTheme { ProfileAvatar("sacha", base + "profiles/avatars/a1") }
        }
        compose.waitUntil(TIMEOUT_MILLIS) { core.requestCount == 1 }
        assertEquals("Bearer token", core.takeRequest().headers["Authorization"])
        compose.waitForIdle()
        compose.onNodeWithText("S").assertIsDisplayed()
    }

    @Test
    fun unauthorizedAvatar_showsTheInitial() = showAvatarAnswered(401)

    @Test
    fun missingAvatar_showsTheInitial() = showAvatarAnswered(404)

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
    }
}
