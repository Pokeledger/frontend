package ca.cstjean.pokeledger.data.auth.remote

import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import okhttp3.Interceptor
import okhttp3.Response

private object Header {
    const val AUTHORIZATION = "Authorization"
    const val BEARER_PREFIX = "Bearer "
}

/**
 * Adds the session token to requests that do not carry an `Authorization` header already (sign-in
 * and sign-up have none to send; renewal and sign-out name their own session).
 */
class BearerInterceptor(private val token: () -> String?) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val current = if (request.tag(BoundSession::class.java) != null) null else token()
        if (current == null ||
            request.header(Header.AUTHORIZATION) != null
        ) {
            return chain.proceed(request)
        }
        val withToken = request.newBuilder().header(
            Header.AUTHORIZATION,
            Header.BEARER_PREFIX + current
        )
        return chain.proceed(withToken.build())
    }
}

/**
 * A `401` on a request that carried a token means the session is lost (docs/api/auth.md): it is
 * reported with that token and never retried. A `401` on the sign-in route is a refused form, not a
 * lost session.
 */
class SessionLostInterceptor(private val onSessionLost: (token: String) -> Unit) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        val token = request.header(Header.AUTHORIZATION)?.removePrefix(Header.BEARER_PREFIX)
        // On these routes a 401 can be a refused password: the caller reads `code` itself.
        val path = request.url.encodedPath
        val readsItsOwn401 = path.endsWith("/auth/login") || path.endsWith("/auth/account")
        if (response.code == HTTP_UNAUTHORIZED && token != null &&
            !readsItsOwn401
        ) {
            onSessionLost(token)
        }
        return response
    }
}
