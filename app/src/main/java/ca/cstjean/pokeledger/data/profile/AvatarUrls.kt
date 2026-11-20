package ca.cstjean.pokeledger.data.profile

import ca.cstjean.pokeledger.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The URL the image loader fetches for an `avatarUrl`. Core answers a path relative
 * to its base URL (`profiles/avatars/{avatarId}`, docs/api-profils.md of Core), so it is resolved
 * against [coreBaseUrl]; an absolute HTTP(S) URL (the simulator's) is kept as it is. Anything that
 * cannot be resolved gives no avatar, and the initial is shown.
 */
internal fun resolveAvatarUrl(
    url: String?,
    coreBaseUrl: String = BuildConfig.CORE_BASE_URL
): String? {
    val value = url?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        value == null -> null
        value.toHttpUrlOrNull() != null -> value
        else -> coreBaseUrl.toHttpUrlOrNull()?.resolve(value)?.toString()
    }
}
