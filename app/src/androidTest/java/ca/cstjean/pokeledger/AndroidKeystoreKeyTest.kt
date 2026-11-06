package ca.cstjean.pokeledger

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.session.AesGcmSessionCipher
import ca.cstjean.pokeledger.data.session.AndroidKeystoreKey
import java.security.GeneralSecurityException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

// Robolectric has no Android Keystore: the real key is checked here, on a device.
@RunWith(AndroidJUnit4::class)
class AndroidKeystoreKeyTest {
    private val cipher = AesGcmSessionCipher(AndroidKeystoreKey::get)
    private val plain = "secret-token".encodeToByteArray()

    @Test
    fun theKeyCannotBeExported() {
        assertNull(AndroidKeystoreKey.get().encoded)
    }

    @Test
    fun roundTrip_throughTheKeystore() {
        val encrypted = cipher.encrypt(plain)

        assertFalse(encrypted.decodeToString().contains("secret-token"))
        assertArrayEquals(plain, cipher.decrypt(encrypted))
    }

    @Test
    fun tamperedData_isRejected() {
        val encrypted = cipher.encrypt(plain)
        encrypted[encrypted.size - 1] = (encrypted.last() + 1).toByte()

        assertTrue(
            runCatching {
                cipher.decrypt(encrypted)
            }.exceptionOrNull() is GeneralSecurityException
        )
    }
}
