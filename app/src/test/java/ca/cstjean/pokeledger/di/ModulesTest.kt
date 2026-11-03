package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.auth.mock.MockAuthApi
import ca.cstjean.pokeledger.data.auth.remote.BearerInterceptor
import ca.cstjean.pokeledger.data.auth.remote.SessionLostInterceptor
import javax.inject.Provider
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ModulesTest {
    private val json = NetworkModule.json()
    private val client = NetworkModule.okHttpClient { error("not used in this test") }
    private val retrofit = NetworkModule.authRetrofit(client, json)

    @Test
    fun authRetrofit_targetsTheAuthService() {
        assertEquals(BuildConfig.AUTH_BASE_URL, retrofit.baseUrl().toString())
    }

    @Test
    fun authRetrofit_neverRetriesSilently() {
        assertFalse((retrofit.callFactory() as OkHttpClient).retryOnConnectionFailure)
    }

    @Test
    fun okHttpClient_addsTheTokenBeforeWatchingForLostSessions() {
        assertEquals(
            listOf(BearerInterceptor::class.java, SessionLostInterceptor::class.java),
            client.interceptors.map { it.javaClass }
        )
    }

    @Test
    fun okHttpClient_hasNoLoggingInterceptor_becauseBodiesHoldSecrets() {
        assertEquals(2, client.interceptors.size)
        assertEquals(0, client.networkInterceptors.size)
    }

    @Test
    fun authApi_followsTheMockSwitch() {
        val api = AuthModule.authApi(Provider { retrofit }, Provider { MockAuthApi(json) })

        assertEquals(BuildConfig.MOCK_AUTH, api is MockAuthApi)
    }
}
