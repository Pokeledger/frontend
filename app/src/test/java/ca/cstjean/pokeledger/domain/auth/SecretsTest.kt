package ca.cstjean.pokeledger.domain.auth

import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import ca.cstjean.pokeledger.ui.register.RegisterUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Passwords must never appear in toString(): logs, crash reports and assertion messages use it. */
class SecretsTest {
    private val secret = "Pikachu25"

    private fun assertMasked(text: String) {
        assertFalse(text, text.contains(secret))
        assertTrue(text, text.contains(Secrets.MASK))
        assertTrue(text, text.contains("ash@example.com"))
    }

    @Test
    fun registrationForm_masksBothPasswords() {
        assertMasked(RegistrationForm("ash@example.com", "ash_ketchum", secret, secret).toString())
    }

    @Test
    fun registerRequest_masksThePassword() {
        assertMasked(RegisterRequestDto("ash@example.com", "ash_ketchum", secret).toString())
    }

    @Test
    fun uiState_masksBothPasswords() {
        val state = RegisterUiState(
            email = "ash@example.com",
            username = "ash_ketchum",
            password = secret,
            passwordConfirmation = secret
        )

        assertMasked(state.toString())
    }
}
