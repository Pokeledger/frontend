package ca.cstjean.pokeledger.data.inventory

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import ca.cstjean.pokeledger.data.inventory.remote.PrivatePhotoInterceptor
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.Possession

/** A possession whose finish the app does not know cannot be shown: it is left out. */
internal fun PossessionDto.toDomain(): Possession? = Finish.fromApi(finish)?.let {
    Possession(
        id = id,
        card = card.toDomain(),
        finish = it,
        quantity = quantity,
        photoUrl = photoUrlOf(photoUrl),
        isCover = cover
    )
}

/**
 * Like the catalog pictures, an `https://` photo is shown; so is the private route of Core, whatever its
 * scheme in debug, once moved onto the Core URL of this app ([PrivatePhotoInterceptor.onCore]). Anything else
 * is no photo.
 */
internal fun photoUrlOf(url: String?, coreBaseUrl: String = BuildConfig.CORE_BASE_URL): String? {
    val photos = PrivatePhotoInterceptor(coreBaseUrl) { null }
    return url?.trim()?.ifEmpty { null }?.let(photos::onCore)?.takeIf(photos::isAcceptedPhoto)
}
