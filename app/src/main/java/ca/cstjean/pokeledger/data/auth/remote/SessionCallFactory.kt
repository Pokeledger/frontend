package ca.cstjean.pokeledger.data.auth.remote

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

/** Marks an HTTP call whose session was captured before it entered OkHttp's background queue. */
internal object BoundSession

/** A queued Core request must never acquire another account's session before it is sent. */
class SessionCallFactory(val client: OkHttpClient, private val token: () -> String?) :
    Call.Factory {
    // A GET can safely recover a connection closed by the server while it sat in the pool.
    // Writes keep their original no-replay policy: an addition may already have reached Core.
    private val readClient = client.newBuilder().retryOnConnectionFailure(true).build()

    override fun newCall(request: Request): Call {
        val current = token()
        val bound = request.newBuilder().tag(BoundSession::class.java, BoundSession)
        if (request.header("Authorization") == null && current != null) {
            bound.header("Authorization", "Bearer $current")
        }
        val transport = if (request.method == "GET") readClient else client
        return transport.newCall(bound.build())
    }
}
