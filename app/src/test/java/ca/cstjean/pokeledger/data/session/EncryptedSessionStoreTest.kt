package ca.cstjean.pokeledger.data.session

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.auth.SavedSession
import ca.cstjean.pokeledger.domain.auth.Session
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.auth.UserRole
import java.security.GeneralSecurityException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog

/** Reversible stand-in for the Keystore cipher: the bytes are reversed and prefixed. */
private class ReversingCipher : SessionCipher {
    var failEncrypt = false
    var failDecrypt = false

    override fun encrypt(plain: ByteArray): ByteArray {
        if (failEncrypt) throw GeneralSecurityException("encrypt: secret-token")
        return byteArrayOf(MARK) + plain.reversedArray()
    }

    override fun decrypt(encrypted: ByteArray): ByteArray {
        if (failDecrypt || encrypted.firstOrNull() != MARK) {
            throw GeneralSecurityException("decrypt: secret-token")
        }
        return encrypted.copyOfRange(1, encrypted.size).reversedArray()
    }

    private companion object {
        const val MARK: Byte = 42
    }
}

@RunWith(AndroidJUnit4::class)
class EncryptedSessionStoreTest {
    private val preferences = ApplicationProvider.getApplicationContext<Context>()
        .getSharedPreferences("session-store-test", Context.MODE_PRIVATE)
    private val cipher = ReversingCipher()
    private val store = EncryptedSessionStore(preferences, cipher, NetworkModule.json())
    private val saved = SavedSession(
        Session(
            token = "secret-token",
            expiresAt = "2027-01-30T12:00:00.000Z",
            user = SessionUser("3f6c", "Ash_Ketchum", UserRole.ADMIN)
        ),
        refreshedAtMillis = 1234L
    )

    @Before
    fun setUp() {
        preferences.edit().clear().commit()
        ShadowLog.clear()
    }

    private fun stored() = preferences.getString("session", null)

    @Test
    fun nothingSaved_readsNull() {
        assertNull(store.read())
    }

    @Test
    fun write_thenRead_returnsTheSameSession() {
        store.write(saved)

        assertEquals(saved, store.read())
    }

    @Test
    fun write_keepsNothingReadableOnDisk() {
        store.write(saved)

        val onDisk = preferences.all.toString()
        assertFalse(onDisk, onDisk.contains("secret-token"))
        assertFalse(onDisk, onDisk.contains("Ash_Ketchum"))
        assertFalse(onDisk, onDisk.contains("3f6c"))
    }

    @Test
    fun write_replacesThePreviousSession() {
        store.write(saved)
        val renewed = saved.copy(refreshedAtMillis = 9999L)

        store.write(renewed)

        assertEquals(renewed, store.read())
    }

    @Test
    fun clear_erasesTheSession() {
        store.write(saved)

        store.clear()

        assertNull(stored())
        assertNull(store.read())
    }

    @Test
    fun unknownRole_isReadAsAUser() {
        store.write(saved)
        val plain = cipher.decrypt(
            android.util.Base64.decode(stored(), android.util.Base64.NO_WRAP)
        )
        val edited = plain.decodeToString().replace("\"admin\"", "\"wizard\"")
        preferences.edit().putString(
            "session",
            android.util.Base64.encodeToString(
                cipher.encrypt(edited.encodeToByteArray()),
                android.util.Base64.NO_WRAP
            )
        ).commit()

        assertEquals(UserRole.USER, store.read()?.session?.user?.role)
    }

    @Test
    fun undecodableData_isErasedWithoutLoggingIt() {
        preferences.edit().putString("session", "not base64 !!").commit()

        assertNull(store.read())

        assertNull(stored())
        assertNoSecretInLogs()
    }

    @Test
    fun decryptionFailure_isErasedWithoutLoggingTheMessage() {
        store.write(saved)
        cipher.failDecrypt = true

        assertNull(store.read())

        assertNull(stored())
        val logs = ShadowLog.getLogsForTag("SessionStore")
        assertEquals(
            "Saved session discarded: java.security.GeneralSecurityException",
            logs.single().msg
        )
        assertNoSecretInLogs()
    }

    @Test
    fun readableDataThatIsNotASession_isErased() {
        preferences.edit().putString(
            "session",
            android.util.Base64.encodeToString(
                cipher.encrypt("{}".encodeToByteArray()),
                android.util.Base64.NO_WRAP
            )
        ).commit()

        assertNull(store.read())

        assertNull(stored())
    }

    @Test
    fun encryptionFailure_savesNothingAndDropsTheOlderSession() {
        store.write(saved)
        cipher.failEncrypt = true

        store.write(saved.copy(refreshedAtMillis = 5L))

        assertNull(stored())
        assertTrue(
            ShadowLog.getLogsForTag("SessionStore").single().msg.startsWith("Session not saved")
        )
        assertNoSecretInLogs()
    }

    private fun assertNoSecretInLogs() {
        ShadowLog.getLogs().forEach { assertFalse(it.msg, it.msg.contains("secret-token")) }
    }
}
