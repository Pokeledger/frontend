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
 * Like the catalog pictures, an `https://` photo is shown; so is the private route of Core (A3.2), whatever its
 * scheme in debug. Anything else is no photo.
 */
internal fun photoUrlOf(url: String?): String? = url?.trim()?.takeIf {
    PrivatePhotoInterceptor(BuildConfig.CORE_BASE_URL) { null }.isAcceptedPhoto(it)
}
