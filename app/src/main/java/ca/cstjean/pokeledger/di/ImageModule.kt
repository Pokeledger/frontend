package ca.cstjean.pokeledger.di

import android.content.Context
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.inventory.mock.MockPhotoFiles
import ca.cstjean.pokeledger.data.inventory.mock.MockPhotoInterceptor
import ca.cstjean.pokeledger.data.inventory.remote.PrivatePhotoInterceptor
import ca.cstjean.pokeledger.domain.auth.SessionManager
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton
import okhttp3.OkHttpClient

/**
 * The image loader of the card pictures, the photos of copies and the avatars. Its HTTP client is its own: it
 * never carries the session, except to the private picture routes of Core
 * (photo of a copy and avatar, [PrivatePhotoInterceptor]).
 * With the simulated
 * inventory (`pokeledger.mock.inventory`), the simulated photo URLs are answered from the phone.
 */
@Module
@InstallIn(SingletonComponent::class)
object ImageModule {
    @Provides
    @Singleton
    fun imageLoader(
        @ApplicationContext context: Context,
        mockPhotos: Provider<MockPhotoFiles>,
        sessions: Provider<SessionManager>
    ): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(
                OkHttpNetworkFetcherFactory(
                    callFactory = {
                        OkHttpClient.Builder().apply {
                            // The session goes to Core's photo and avatar routes only.
                            addInterceptor(
                                PrivatePhotoInterceptor(BuildConfig.CORE_BASE_URL) {
                                    sessions.get().token
                                }
                            )
                            if (BuildConfig.MOCK_INVENTORY || BuildConfig.MOCK_PHOTOS) {
                                addInterceptor(MockPhotoInterceptor(mockPhotos.get()))
                            }
                        }.build()
                    }
                )
            )
        }
        .build()
}
