package ca.cstjean.pokeledger

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/** The image loader of every picture comes from Hilt (ImageModule), built the first time a picture shows. */
@HiltAndroidApp
class PokeLedgerApplication :
    Application(),
    SingletonImageLoader.Factory {
    @Inject
    lateinit var imageLoader: Lazy<ImageLoader>

    // Before the injection (never in practice: Hilt injects in onCreate), Coil's default loader.
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        if (::imageLoader.isInitialized) imageLoader.get() else ImageLoader(context)
}
