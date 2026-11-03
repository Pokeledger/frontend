package ca.cstjean.pokeledger.data.session

import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import ca.cstjean.pokeledger.domain.auth.SavedSession
import ca.cstjean.pokeledger.domain.auth.Session
import ca.cstjean.pokeledger.domain.auth.SessionStore
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.auth.UserRole
import javax.inject.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What is encrypted and saved. The whole record is encrypted, so nothing about the user is readable. */
@Serializable
private data class SavedSessionRecord(
    val token: String,
    val expiresAt: String,
    val userId: String,
    val username: String,
    val role: String,
    val refreshedAtMillis: Long
)

/**
 * Keeps the session in a private preferences file, as a single record encrypted by [cipher]. Reading
 * what cannot be decrypted or decoded (damaged data, key lost after a lock screen change or a restore)
 * erases it: the user signs in again instead of staying stuck. Writes use `commit` so that erasing
 * is done when [clear] returns.
 */
class EncryptedSessionStore @Inject constructor(
    private val preferences: SharedPreferences,
    private val cipher: SessionCipher,
    private val json: Json
) : SessionStore {

    override fun read(): SavedSession? {
        val encoded = preferences.getString(KEY_SESSION, null) ?: return null
        return try {
            val plain = cipher.decrypt(Base64.decode(encoded, Base64.NO_WRAP))
            json.decodeFromString<SavedSessionRecord>(plain.decodeToString()).toSaved()
        } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
            // The type only: the message could quote the data.
            Log.w(TAG, "Saved session discarded: ${failure.javaClass.name}")
            clear()
            null
        }
    }

    override fun write(saved: SavedSession) {
        val encoded = try {
            val plain = json.encodeToString(saved.toRecord()).encodeToByteArray()
            Base64.encodeToString(cipher.encrypt(plain), Base64.NO_WRAP)
        } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
            // Without a saved session the user signs in again at the next launch; this one goes on.
            Log.w(TAG, "Session not saved: ${failure.javaClass.name}")
            clear()
            return
        }
        preferences.edit().putString(KEY_SESSION, encoded).commit()
    }

    override fun clear() {
        preferences.edit().remove(KEY_SESSION).commit()
    }

    private fun SavedSession.toRecord() = SavedSessionRecord(
        token = session.token,
        expiresAt = session.expiresAt,
        userId = session.user.id,
        username = session.user.username,
        role = if (session.user.role == UserRole.ADMIN) ROLE_ADMIN else ROLE_USER,
        refreshedAtMillis = refreshedAtMillis
    )

    private fun SavedSessionRecord.toSaved() = SavedSession(
        session = Session(
            token = token,
            expiresAt = expiresAt,
            user = SessionUser(userId, username, UserRole.fromContract(role))
        ),
        refreshedAtMillis = refreshedAtMillis
    )

    companion object {
        const val FILE_NAME = "pokeledger_session"
        private const val KEY_SESSION = "session"
        private const val TAG = "SessionStore"
        private const val ROLE_ADMIN = "admin"
        private const val ROLE_USER = "user"
    }
}
