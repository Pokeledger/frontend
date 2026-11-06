package ca.cstjean.pokeledger.domain.auth

import ca.cstjean.pokeledger.data.auth.remote.LoginRequestDto
import ca.cstjean.pokeledger.data.auth.remote.LoginResponseDto
import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import ca.cstjean.pokeledger.data.auth.remote.SessionUserDto
import ca.cstjean.pokeledger.ui.login.LoginUiState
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

    @Test
    fun loginForm_masksThePassword() {
        assertMasked(LoginForm("ash@example.com", secret).toString())
    }

    @Test
    fun loginRequest_masksThePassword() {
        assertMasked(LoginRequestDto("ash@example.com", secret).toString())
    }

    @Test
    fun loginUiState_masksThePassword() {
        assertMasked(LoginUiState(identifier = "ash@example.com", password = secret).toString())
    }

    @Test
    fun session_masksTheToken() {
        val session =
            Session(
                "opaque-token-123",
                "2027-01-30T12:00:00.000Z",
                SessionUser("1", "ash", UserRole.USER)
            )

        val text = session.toString()

        assertFalse(text, text.contains("opaque-token-123"))
        assertTrue(text, text.contains(Secrets.MASK))
    }

    @Test
    fun loginResponse_masksTheToken() {
        val response =
            LoginResponseDto("opaque-token-123", "2027", SessionUserDto("1", "ash", "user"))

        val text = response.toString()

        assertFalse(text, text.contains("opaque-token-123"))
        assertTrue(text, text.contains(Secrets.MASK))
    }

    @Test
    fun loginResult_masksTheTokenThroughItsSession() {
        val result = LoginResult.Success(
            Session("opaque-token-123", "2027", SessionUser("1", "ash", UserRole.USER))
        )

        assertFalse(result.toString().contains("opaque-token-123"))
    }
}
