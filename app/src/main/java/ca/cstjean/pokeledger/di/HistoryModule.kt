package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.history.HistoryRepositoryImpl
import ca.cstjean.pokeledger.data.history.mock.MockHistoryApi
import ca.cstjean.pokeledger.data.history.remote.HistoryApi
import ca.cstjean.pokeledger.domain.history.HistoryRepository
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
object HistoryModule {
    /**
     * Mock switch of the history feature (`pokeledger.mock.history`). To remove the mock, delete
     * data/history/mock, the `mock` parameter and the switch, and keep the Retrofit implementation.
     */
    @Provides
    @Singleton
    fun historyApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockHistoryApi>
    ): HistoryApi = if (BuildConfig.MOCK_HISTORY) mock.get() else retrofit.get().create()
}

@Module
@InstallIn(SingletonComponent::class)
interface HistoryBindings {
    @Binds
    fun historyRepository(impl: HistoryRepositoryImpl): HistoryRepository
}
