package ca.cstjean.pokeledger.data.common.mock

import ca.cstjean.pokeledger.domain.auth.SessionManager
import ca.cstjean.pokeledger.domain.auth.SessionState
import java.security.MessageDigest
import javax.inject.Provider

/** The identity presented to simulated Core services; remote tokens are never copied to the mock. */
sealed interface MockIdentity {
    data class Simulated(val token: String) : MockIdentity

    data class Remote(
        val userId: String,
        val sessionKey: String? = null,
        val username: String? = null
    ) : MockIdentity
}

fun interface MockIdentitySource {
    fun current(): MockIdentity?
}

/** Reads the session lazily: the session manager itself may depend on simulated Auth. */
class SessionMockIdentitySource(
    private val sessions: Provider<SessionManager>,
    private val mockAuth: Boolean
) : MockIdentitySource {
    override fun current(): MockIdentity? {
        val manager = sessions.get()
        return if (mockAuth) {
            manager.token?.let { MockIdentity.Simulated(it) }
        } else {
            (manager.state.value as? SessionState.SignedIn)?.let {
                MockIdentity.Remote(
                    it.user.id,
                    manager.token?.let { token ->
                        MessageDigest.getInstance("SHA-256")
                            .digest(token.toByteArray()).joinToString("") { byte ->
                                "%02x".format(byte)
                            }
                    },
                    it.user.username
                )
            }
        }
    }
}
