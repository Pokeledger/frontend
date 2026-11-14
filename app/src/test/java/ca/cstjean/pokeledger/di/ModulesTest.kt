package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.auth.mock.MockAuthApi
import ca.cstjean.pokeledger.data.auth.remote.BearerInterceptor
import ca.cstjean.pokeledger.data.auth.remote.SessionCallFactory
import ca.cstjean.pokeledger.data.auth.remote.SessionLostInterceptor
import ca.cstjean.pokeledger.data.binders.mock.MockBindersApi
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.goals.mock.MockGoalsApi
import ca.cstjean.pokeledger.data.history.mock.MockHistoryApi
import ca.cstjean.pokeledger.data.inventory.mock.InMemoryMockPhotoFiles
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.data.valuation.mock.MockValuationApi
import javax.inject.Provider
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import retrofit2.create

class ModulesTest {
    private val json = NetworkModule.json()
    private val client = NetworkModule.okHttpClient { error("not used in this test") }
    private val retrofit = NetworkModule.authRetrofit(client, json)
    private val server = TestServer().server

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
        val api = AuthModule.authApi(Provider { retrofit }, Provider { MockAuthApi(json, server) })

        assertEquals(BuildConfig.MOCK_AUTH, api is MockAuthApi)
    }

    @Test
    fun coreRetrofit_targetsTheCoreService_andNeverRetriesSilently() {
        val core = NetworkModule.coreRetrofit(client, json)

        assertEquals(BuildConfig.CORE_BASE_URL, core.baseUrl().toString())
        assertFalse((core.callFactory() as SessionCallFactory).client.retryOnConnectionFailure)
    }

    @Test
    fun catalogAndInventoryApis_followTheirMockSwitches() {
        val core = NetworkModule.coreRetrofit(client, json)

        val catalog = CollectionModule.catalogApi(
            Provider {
                core
            },
            Provider { MockCatalogApi(json) },
            server
        )
        val inventory =
            CollectionModule.inventoryApi(
                Provider {
                    core
                },
                Provider { MockInventoryApi(json, server, InMemoryMockPhotoFiles()) },
                server,
                Provider { catalog }
            )

        assertEquals(BuildConfig.MOCK_CATALOG, catalog is MockCatalogApi)
        assertEquals(BuildConfig.MOCK_INVENTORY, inventory is MockInventoryApi)
    }

    @Test
    fun mockModule_readsTheIdentityOfTheCurrentSession() {
        val source = MockModule.mockIdentitySource { error("no session manager in this test") }

        assertEquals(
            "no session manager in this test",
            runCatching { source.current() }.exceptionOrNull()?.message
        )
    }

    @Test
    fun goalsApi_followsItsMockSwitch() {
        val core = NetworkModule.coreRetrofit(client, json)
        val goals = GoalsModule.goalsApi(
            Provider {
                core
            },
            Provider { MockGoalsApi(json, server) },
            core.create<CatalogApi>(),
            core.create<InventoryApi>(),
            server
        )

        assertEquals(BuildConfig.MOCK_GOALS, goals is MockGoalsApi)
    }

    @Test
    fun bindersApi_followsItsMockSwitch() {
        val core = NetworkModule.coreRetrofit(client, json)
        val binders = BindersModule.bindersApi(
            Provider { core },
            Provider { MockBindersApi(json, server) },
            core.create<InventoryApi>(),
            core.create<CatalogApi>(),
            server
        )

        assertEquals(BuildConfig.MOCK_BINDERS, binders is MockBindersApi)
    }

    @Test
    fun historyApi_followsItsMockSwitch() {
        val core = NetworkModule.coreRetrofit(client, json)
        val history = HistoryModule.historyApi(
            Provider { core },
            Provider { MockHistoryApi(json, server) }
        )

        assertEquals(BuildConfig.MOCK_HISTORY, history is MockHistoryApi)
    }

    @Test
    fun valuationApi_followsItsOwnMockSwitch() {
        val core = NetworkModule.coreRetrofit(client, json)
        val valuation = ValuationModule.valuationApi(
            Provider { core },
            Provider { MockValuationApi(json, server, core.create<InventoryApi>()) }
        )
        assertEquals(BuildConfig.MOCK_VALUATION, valuation is MockValuationApi)
    }
}
