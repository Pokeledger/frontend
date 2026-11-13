package ca.cstjean.pokeledger.di

import android.content.Context
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.inventory.mock.MockPhotoFiles
import ca.cstjean.pokeledger.data.inventory.mock.MockPhotoInterceptor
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
 * The image loader of the card pictures and of the photos of copies. Its HTTP client is its own: it never
 * carries the session (the picture URLs are public or signed, docs/api/inventory.md). With the simulated
 * inventory (`pokeledger.mock.inventory`), the simulated photo URLs are answered from the phone.
 */
@Module
@InstallIn(SingletonComponent::class)
object ImageModule {
    @Provides
    @Singleton
    fun imageLoader(
        @ApplicationContext context: Context,
        mockPhotos: Provider<MockPhotoFiles>
    ): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(
                OkHttpNetworkFetcherFactory(
                    callFactory = {
                        OkHttpClient.Builder().apply {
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
