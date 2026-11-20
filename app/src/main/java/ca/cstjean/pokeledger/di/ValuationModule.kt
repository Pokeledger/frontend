package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.valuation.ValuationRepositoryImpl
import ca.cstjean.pokeledger.data.valuation.mock.MockValuationApi
import ca.cstjean.pokeledger.data.valuation.remote.ValuationApi
import ca.cstjean.pokeledger.domain.valuation.ValuationRepository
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
object ValuationModule {
    @Provides
    @Singleton
    fun valuationApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockValuationApi>
    ): ValuationApi = if (BuildConfig.MOCK_VALUATION) mock.get() else retrofit.get().create()
}

@Module
@InstallIn(SingletonComponent::class)
interface ValuationBindings {
    @Binds
    fun valuationRepository(impl: ValuationRepositoryImpl): ValuationRepository
}
