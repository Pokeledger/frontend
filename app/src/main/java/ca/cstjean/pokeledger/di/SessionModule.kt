package ca.cstjean.pokeledger.di

import android.content.Context
import android.content.SharedPreferences
import ca.cstjean.pokeledger.data.session.AesGcmSessionCipher
import ca.cstjean.pokeledger.data.session.AndroidKeystoreKey
import ca.cstjean.pokeledger.data.session.EncryptedSessionStore
import ca.cstjean.pokeledger.data.session.SessionCipher
import ca.cstjean.pokeledger.domain.auth.SessionStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton
import kotlinx.serialization.json.Json

@Module
@InstallIn(SingletonComponent::class)
object SessionModule {
    @Provides
    @Singleton
    fun sessionStore(@ApplicationContext context: Context, json: Json): SessionStore {
        val preferences: SharedPreferences =
            context.getSharedPreferences(EncryptedSessionStore.FILE_NAME, Context.MODE_PRIVATE)
        val cipher: SessionCipher = AesGcmSessionCipher(AndroidKeystoreKey::get)
        return EncryptedSessionStore(preferences, cipher, json)
    }

    @Provides
    fun clock(): Clock = Clock.systemUTC()
}
