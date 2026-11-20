package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.auth.remote.BearerInterceptor
import ca.cstjean.pokeledger.data.auth.remote.SessionCallFactory
import ca.cstjean.pokeledger.data.auth.remote.SessionLostInterceptor
import ca.cstjean.pokeledger.domain.auth.SessionManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Provider
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Retrofit instance of the Auth service (accounts and tokens). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AuthService

/** Retrofit instance of the Core service (catalog, inventory and the rest of the business). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CoreService

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    private const val CONNECT_TIMEOUT_SECONDS = 15L
    private const val READ_TIMEOUT_SECONDS = 45L
    private const val CALL_TIMEOUT_SECONDS = 60L
    private const val MAX_IDLE_CONNECTIONS = 5
    private const val KEEP_ALIVE_SECONDS = 4L

    @Provides
    @Singleton
    fun json(): Json = Json { ignoreUnknownKeys = true }

    // No logging interceptor: request bodies contain passwords and responses contain the token.
    // The session manager is reached through a Provider: it needs the Auth API, which needs this client.
    @Provides
    @Singleton
    fun okHttpClient(sessions: Provider<SessionManager>): OkHttpClient = OkHttpClient.Builder()
        // Auth and Core (Node) close an idle connection after 5 s. Writes are never retried (an add would be
        // counted twice), so a write sent on a connection the server already closed failed with "server
        // unreachable" after a short pause (seen on the phone). Idle connections are dropped before that.
        .connectionPool(ConnectionPool(MAX_IDLE_CONNECTIONS, KEEP_ALIVE_SECONDS, TimeUnit.SECONDS))
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .addInterceptor(BearerInterceptor { sessions.get().token })
        .addInterceptor(SessionLostInterceptor { sessions.get().sessionLost(it) })
        .build()

    // No silent retry: a replayed sign-up whose first attempt created the account would answer
    // "email already used" to its own owner.
    @Provides
    @Singleton
    @AuthService
    fun authRetrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.AUTH_BASE_URL)
        .client(client.newBuilder().retryOnConnectionFailure(false).build())
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    // No silent retry either: a replayed "add 2 cards" whose first attempt reached the server would
    // end with 4 (additions accumulate).
    @Provides
    @Singleton
    @CoreService
    fun coreRetrofit(
        client: OkHttpClient,
        json: Json,
        sessions: Provider<SessionManager>? = null
    ): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.CORE_BASE_URL)
        .callFactory(
            SessionCallFactory(client.newBuilder().retryOnConnectionFailure(false).build()) {
                sessions?.get()?.token
            }
        )
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
}
