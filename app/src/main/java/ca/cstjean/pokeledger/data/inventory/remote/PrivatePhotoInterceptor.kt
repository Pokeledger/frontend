package ca.cstjean.pokeledger.data.inventory.remote

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Adds the session to the image loader's requests for the private photo of a copy only (A3.2:
 * `GET /collection/items/{itemId}/photo` on Core). Every other picture (public catalog images, other hosts, other
 * paths of Core) is fetched without it, so the session never leaves for a public domain.
 */
class PrivatePhotoInterceptor(coreBaseUrl: String, private val token: () -> String?) : Interceptor {
    private val core: HttpUrl? = coreBaseUrl.toHttpUrlOrNull()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val session = token()
        return if (session != null && isPrivatePhoto(request.url)) {
            chain.proceed(request.newBuilder().header("Authorization", "Bearer $session").build())
        } else {
            chain.proceed(request)
        }
    }

    fun isPrivatePhoto(url: HttpUrl): Boolean {
        val base = core ?: return false
        val path = url.encodedPath.removePrefix(base.encodedPath.removeSuffix("/"))
        return url.scheme == base.scheme && url.host == base.host && url.port == base.port &&
            url.encodedPath.startsWith(base.encodedPath.removeSuffix("/") + "/") &&
            PHOTO_PATH.matches(path)
    }

    /** Whether [url] may be shown as the photo of a copy: public HTTPS, or the private route of Core. */
    fun isAcceptedPhoto(url: String): Boolean =
        url.startsWith("https://") || url.toHttpUrlOrNull()?.let(::isPrivatePhoto) == true

    private companion object {
        val PHOTO_PATH = Regex("""/collection/items/[^/]+/photo""")
    }
}
