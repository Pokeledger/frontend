package ca.cstjean.pokeledger.data.session

import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cipher with a software key; the Android Keystore key is checked on a device (androidTest). */
class AesGcmSessionCipherTest {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val cipher = AesGcmSessionCipher { key }
    private val plain = "secret-token".encodeToByteArray()

    @Test
    fun roundTrip_returnsTheOriginal() {
        assertArrayEquals(plain, cipher.decrypt(cipher.encrypt(plain)))
    }

    @Test
    fun output_doesNotContainThePlainText_andChangesEveryTime() {
        val first = cipher.encrypt(plain)
        val second = cipher.encrypt(plain)

        assertFalse(first.decodeToString().contains("secret-token"))
        assertFalse(first.contentEquals(second))
    }

    @Test
    fun tamperedData_isRejected() {
        val encrypted = cipher.encrypt(plain)
        encrypted[encrypted.size - 1] = (encrypted.last() + 1).toByte()

        val failure = runCatching { cipher.decrypt(encrypted) }.exceptionOrNull()

        assertTrue(failure is GeneralSecurityException)
    }

    @Test
    fun tooShortData_isRejected() {
        val failure = runCatching { cipher.decrypt(ByteArray(4)) }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
        assertEquals("Encrypted data is too short", failure?.message)
    }
}
