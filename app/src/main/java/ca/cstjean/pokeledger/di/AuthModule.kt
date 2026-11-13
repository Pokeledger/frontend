package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.auth.AuthRepositoryImpl
import ca.cstjean.pokeledger.data.auth.PasswordRecoveryRepositoryImpl
import ca.cstjean.pokeledger.data.auth.mock.MockAuthApi
import ca.cstjean.pokeledger.data.auth.mock.MockPasswordRecoveryApi
import ca.cstjean.pokeledger.data.auth.remote.AuthApi
import ca.cstjean.pokeledger.data.auth.remote.PasswordRecoveryApi
import ca.cstjean.pokeledger.data.profile.ProfileRepositoryImpl
import ca.cstjean.pokeledger.data.profile.mock.MockProfileApi
import ca.cstjean.pokeledger.data.profile.remote.ProfileApi
import ca.cstjean.pokeledger.domain.auth.AuthRepository
import ca.cstjean.pokeledger.domain.auth.PasswordRecoveryRepository
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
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
object AuthModule {
    /**
     * Mock switch of the auth feature (`pokeledger.mock.auth`). To remove the mock, delete
     * data/auth/mock, the `mock` parameter and the switch, and keep the Retrofit implementation.
     */
    @Provides
    @Singleton
    fun authApi(@AuthService retrofit: Provider<Retrofit>, mock: Provider<MockAuthApi>): AuthApi =
        if (BuildConfig.MOCK_AUTH) mock.get() else retrofit.get().create()

    @Provides
    @Singleton
    fun recoveryApi(
        @AuthService retrofit: Provider<Retrofit>,
        mock: Provider<MockPasswordRecoveryApi>
    ): PasswordRecoveryApi = if (BuildConfig.MOCK_RECOVERY) mock.get() else retrofit.get().create()

    @Provides
    @Singleton
    fun profileApi(
        @AuthService retrofit: Provider<Retrofit>,
        mock: Provider<MockProfileApi>
    ): ProfileApi = if (BuildConfig.MOCK_PROFILE) mock.get() else retrofit.get().create()
}

@Module
@InstallIn(SingletonComponent::class)
interface AuthBindings {
    @Binds
    fun authRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    fun recoveryRepository(impl: PasswordRecoveryRepositoryImpl): PasswordRecoveryRepository

    @Binds
    fun profileRepository(impl: ProfileRepositoryImpl): ProfileRepository
}
