package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.binders.BinderRepositoryImpl
import ca.cstjean.pokeledger.data.binders.mock.MockBindersApi
import ca.cstjean.pokeledger.data.binders.remote.BindersApi
import ca.cstjean.pokeledger.data.binders.remote.CoreBinderRoutes
import ca.cstjean.pokeledger.data.binders.remote.CoreV1BindersApi
import ca.cstjean.pokeledger.data.common.mock.MockServer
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
        server: MockServer
    ): BindersApi = if (BuildConfig.MOCK_BINDERS) {
        mock.get()
    } else {
        CoreV1BindersApi(retrofit.get().create<CoreBinderRoutes>(), server)
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface BindersBindings {
    @Binds
    fun binderRepository(impl: BinderRepositoryImpl): BinderRepository
}
