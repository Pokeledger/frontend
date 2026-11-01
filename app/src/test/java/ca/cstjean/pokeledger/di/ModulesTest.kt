package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.auth.mock.MockAuthApi
import javax.inject.Provider
import org.junit.Assert.assertEquals
import org.junit.Test

class ModulesTest {
    private val json = NetworkModule.json()
    private val retrofit = NetworkModule.authRetrofit(NetworkModule.okHttpClient(), json)

    @Test
    fun authRetrofit_targetsTheAuthService() {
        assertEquals(BuildConfig.AUTH_BASE_URL, retrofit.baseUrl().toString())
    }

    @Test
    fun authApi_followsTheMockSwitch() {
        val api = AuthModule.authApi(Provider { retrofit }, Provider { MockAuthApi(json) })

        assertEquals(BuildConfig.MOCK_AUTH, api is MockAuthApi)
    }
}
