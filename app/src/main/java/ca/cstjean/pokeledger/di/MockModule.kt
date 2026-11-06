package ca.cstjean.pokeledger.di

import android.content.Context
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.common.mock.MockIdentitySource
import ca.cstjean.pokeledger.data.common.mock.MockStorage
import ca.cstjean.pokeledger.data.common.mock.PreferencesMockStorage
import ca.cstjean.pokeledger.data.common.mock.SessionMockIdentitySource
import ca.cstjean.pokeledger.domain.auth.SessionManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton

/**
 * What the simulated server needs: a file to keep its data, and the identity of the current session (the
 * simulated APIs are called without OkHttp, so they do not see the `Authorization` header). Only built
 * when a `pokeledger.mock.*` switch is on. Delete with the mocks.
 */
@Module
@InstallIn(SingletonComponent::class)
object MockModule {
    @Provides
    @Singleton
    fun mockStorage(@ApplicationContext context: Context): MockStorage = PreferencesMockStorage(
        context.getSharedPreferences(PreferencesMockStorage.FILE_NAME, Context.MODE_PRIVATE)
    )

    // Through a Provider: the session manager needs the Auth API, which may be the simulated one.
    @Provides
    fun mockIdentitySource(sessions: Provider<SessionManager>): MockIdentitySource =
        SessionMockIdentitySource(sessions, BuildConfig.MOCK_AUTH)
}
