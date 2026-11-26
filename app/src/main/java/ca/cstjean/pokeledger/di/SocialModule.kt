package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.inventory.remote.CoreV1InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.data.preferences.AccountPreferencesRepositoryImpl
import ca.cstjean.pokeledger.data.preferences.mock.MockPreferencesApi
import ca.cstjean.pokeledger.data.preferences.remote.PreferencesApi
import ca.cstjean.pokeledger.data.profile.ProfileRepositoryImpl
import ca.cstjean.pokeledger.data.profile.SocialRepositoryImpl
import ca.cstjean.pokeledger.data.profile.mock.MockProfileApi
import ca.cstjean.pokeledger.data.profile.mock.MockSocialApi
import ca.cstjean.pokeledger.data.profile.remote.ProfileApi
import ca.cstjean.pokeledger.data.profile.remote.SocialApi
import ca.cstjean.pokeledger.data.trades.TradeRepositoryImpl
import ca.cstjean.pokeledger.data.trades.mock.MockTradesApi
import ca.cstjean.pokeledger.data.trades.remote.TradesApi
import ca.cstjean.pokeledger.domain.preferences.AccountPreferencesRepository
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.profile.SocialRepository
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton
import retrofit2.Retrofit
import retrofit2.create

/**
 * Profiles, friends and trades, all on Core and absent from Core main. Mock switches
 * `pokeledger.mock.profile` and `pokeledger.mock.trades`; to remove a mock, delete its folder, the `mock` parameter
 * and the switch, and keep the Retrofit implementation.
 */
@Module
@InstallIn(SingletonComponent::class)
object SocialModule {
    @Provides
    @Singleton
    fun socialApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockSocialApi>
    ): SocialApi = if (BuildConfig.MOCK_PROFILE) mock.get() else retrofit.get().create()

    @Provides
    @Singleton
    fun profileApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockProfileApi>
    ): ProfileApi = if (BuildConfig.MOCK_PROFILE) mock.get() else retrofit.get().create()

    /** Display preferences of the account, simulated with the profile (`pokeledger.mock.profile`). */
    @Provides
    @Singleton
    fun preferencesApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockPreferencesApi>
    ): PreferencesApi = if (BuildConfig.MOCK_PROFILE) mock.get() else retrofit.get().create()

    /** With the inventory on Core, the simulated trades first read the real stock of the account. */
    @Provides
    @Singleton
    fun tradesApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockTradesApi>,
        inventory: Provider<InventoryApi>
    ): TradesApi = when {
        !BuildConfig.MOCK_TRADES -> retrofit.get().create()

        BuildConfig.MOCK_INVENTORY -> mock.get()

        else -> {
            val real = inventory.get() as? CoreV1InventoryApi
            if (real == null) mock.get() else mock.get().withInventory { real.syncForMocks() }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface SocialBindings {
    @Binds
    fun socialRepository(impl: SocialRepositoryImpl): SocialRepository

    @Binds
    fun profileRepository(impl: ProfileRepositoryImpl): ProfileRepository

    @Binds
    fun tradeRepository(impl: TradeRepositoryImpl): TradeRepository

    @Binds
    fun accountPreferencesRepository(
        impl: AccountPreferencesRepositoryImpl
    ): AccountPreferencesRepository
}
