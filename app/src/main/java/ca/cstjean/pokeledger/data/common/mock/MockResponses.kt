package ca.cstjean.pokeledger.data.common.mock

import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.auth.remote.ApiFieldErrorDto
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/** Error answers of the simulated Core services, in the common format of docs/api/inventory.md. */
internal class MockResponses(private val json: Json) {

    fun <T> error(statusCode: Int, code: String, vararg fields: Pair<String, String>): Response<T> {
        val body = ApiErrorDto(
            statusCode = statusCode,
            code = code,
            message = "Simulated $code.",
            errors = fields.map { (field, fieldCode) -> ApiFieldErrorDto(field, fieldCode) }
        )
        return Response.error(
            statusCode,
            json.encodeToString(body).toResponseBody("application/json".toMediaType())
        )
    }

    fun <T> invalid(field: String, code: String): Response<T> =
        error(HTTP_BAD_REQUEST, "VALIDATION_FAILED", field to code)

    /** C0: a query value that is invalid, empty or unknown. */
    fun <T> invalidQuery(field: String): Response<T> =
        error(HTTP_BAD_REQUEST, "INVALID_QUERY", field to "INVALID")

    companion object {
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_NOT_FOUND = 404
        const val HTTP_CONFLICT = 409
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val HTTP_INTERNAL_ERROR = 500
    }
}
