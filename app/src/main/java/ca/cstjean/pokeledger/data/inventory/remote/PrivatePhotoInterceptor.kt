package ca.cstjean.pokeledger.data.inventory.remote

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Adds the session to the image loader's requests for the two private pictures of Core only:
 * the photo of a copy (`GET /collection/items/{itemId}/photo`) and a profile avatar
 * (`GET /profiles/avatars/{avatarId}`, readable by any signed-in account). Every
 * other picture (public catalog images, other hosts, other paths or methods of Core) is fetched
 * without it, so the session never leaves for another host. The token is never logged.
 */
class PrivatePhotoInterceptor(coreBaseUrl: String, private val token: () -> String?) : Interceptor {
    private val core: HttpUrl? = coreBaseUrl.toHttpUrlOrNull()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val session = token()
        return if (session != null && request.method == "GET" && carriesSession(request.url)) {
            chain.proceed(request.newBuilder().header("Authorization", "Bearer $session").build())
        } else {
            chain.proceed(request)
        }
    }

    /** Whether [url] is one of the private pictures of Core: a copy's photo or an avatar. */
    fun carriesSession(url: HttpUrl): Boolean =
        corePath(url)?.let { PHOTO_PATH.matches(it) || AVATAR_PATH.matches(it) } == true

    /** Whether [url] is the private photo of a copy on Core. */
    fun isPrivatePhoto(url: HttpUrl): Boolean = corePath(url)?.let(PHOTO_PATH::matches) == true

    /** Whether [url] may be shown as the photo of a copy: public HTTPS, or the private route of Core. */
    fun isAcceptedPhoto(url: String): Boolean =
        url.startsWith("https://") || url.toHttpUrlOrNull()?.let(::isPrivatePhoto) == true

    /** The path of [url] under the base URL of Core, or null when [url] is not on Core. */
    private fun corePath(url: HttpUrl): String? {
        val base = core ?: return null
        val prefix = base.encodedPath.removeSuffix("/")
        val onCore = url.scheme == base.scheme && url.host == base.host && url.port == base.port &&
            url.encodedPath.startsWith("$prefix/")
        return if (onCore) url.encodedPath.removePrefix(prefix) else null
    }

    private companion object {
        val PHOTO_PATH = Regex("""/collection/items/[^/]+/photo""")
        val AVATAR_PATH = Regex("""/profiles/avatars/[^/]+""")
    }
}
