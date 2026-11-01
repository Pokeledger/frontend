package ca.cstjean.pokeledger.data.auth.remote

import ca.cstjean.pokeledger.di.NetworkModule
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** JSON shapes of docs/api/auth-register.md. */
class AuthDtosTest {
    private val json = NetworkModule.json()
    private val jsonWithDefaults = Json(json) { encodeDefaults = true }

    @Test
    fun registerRequest_hasTheContractFields() {
        val dto = RegisterRequestDto("ash@example.com", "ash_ketchum", "Pikachu25")
        val encoded = json.encodeToString(dto)

        assertEquals(
            """{"email":"ash@example.com","username":"ash_ketchum","password":"Pikachu25"}""",
            encoded
        )
        assertEquals(dto, json.decodeFromString<RegisterRequestDto>(encoded))
    }

    @Test
    fun account_roundTrips() {
        val dto = AccountDto("6f1c", "ash@example.com", "ash_ketchum", "2026-11-01T12:00:00.000Z")

        assertEquals(dto, json.decodeFromString<AccountDto>(json.encodeToString(dto)))
    }

    @Test
    fun apiError_omitsDefaultValuesUnlessAsked() {
        val minimal = ApiErrorDto(500, "INTERNAL_ERROR")

        assertEquals("""{"statusCode":500,"code":"INTERNAL_ERROR"}""", json.encodeToString(minimal))
        assertEquals(
            """{"statusCode":500,"code":"INTERNAL_ERROR","message":"","errors":[]}""",
            jsonWithDefaults.encodeToString(minimal)
        )
        assertEquals(
            minimal,
            json.decodeFromString<ApiErrorDto>("""{"statusCode":500,"code":"INTERNAL_ERROR"}""")
        )
    }

    @Test
    fun apiErrorWithFieldErrors_roundTrips() {
        val dto = ApiErrorDto(
            statusCode = 409,
            code = "ACCOUNT_CONFLICT",
            message = "Email or username already used.",
            errors = listOf(ApiFieldErrorDto("email", "ALREADY_USED"))
        )

        assertEquals(dto, json.decodeFromString<ApiErrorDto>(json.encodeToString(dto)))
    }

    @Test
    fun missingRequiredFields_areRejected() {
        assertThrows(SerializationException::class.java) {
            json.decodeFromString<RegisterRequestDto>("""{"email":"ash@example.com"}""")
        }
        assertThrows(SerializationException::class.java) {
            json.decodeFromString<AccountDto>("""{"id":"6f1c"}""")
        }
        assertThrows(SerializationException::class.java) {
            json.decodeFromString<ApiErrorDto>("""{"code":"INTERNAL_ERROR"}""")
        }
        assertThrows(SerializationException::class.java) {
            json.decodeFromString<ApiFieldErrorDto>("""{"field":"email"}""")
        }
    }
}
