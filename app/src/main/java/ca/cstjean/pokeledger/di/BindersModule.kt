package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.binders.BinderRepositoryImpl
import ca.cstjean.pokeledger.data.binders.mock.MockBindersApi
import ca.cstjean.pokeledger.data.binders.remote.BindersApi
import ca.cstjean.pokeledger.data.binders.remote.CoreV1BinderRoutes
import ca.cstjean.pokeledger.data.binders.remote.CoreV1BindersApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.domain.binders.BinderRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton
import retrofit2.Retrofit
import retrofit2.create

@Module
@InstallIn(SingletonComponent::class)
object BindersModule {
    /**
     * Mock switch of the binders feature (`pokeledger.mock.binders`). To remove the mock, delete
     * data/binders/mock, the `mock` parameter and the switch, and keep the Retrofit implementation.
     * Singleton: the simulated server is shared and must survive screen changes.
     */
    @Provides
    @Singleton
    fun bindersApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockBindersApi>,
        inventory: InventoryApi,
        catalog: CatalogApi,
        server: MockServer
    ): BindersApi = if (BuildConfig.MOCK_BINDERS) {
        mock.get()
    } else {
        val remote = retrofit.get()
        CoreV1BindersApi(
            remote.create<CoreV1BinderRoutes>(),
            inventory,
            catalog as? CoreV1CatalogApi
                ?: CoreV1CatalogApi(remote.create(), catalog, remote.create(), server),
            server
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface BindersBindings {
    @Binds
    fun binderRepository(impl: BinderRepositoryImpl): BinderRepository
}
