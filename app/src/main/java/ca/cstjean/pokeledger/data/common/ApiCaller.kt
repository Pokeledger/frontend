package ca.cstjean.pokeledger.data.common

import android.util.Log
import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.domain.common.RequestFailure
import java.io.IOException
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.Response

/** What a Core call came back with, before the repository gives it a business meaning. */
sealed interface ApiOutcome<out T> {
    data class Success<T>(val body: T, val statusCode: Int) : ApiOutcome<T>

    /** The server refused the request with the common error format (400, 404, 409, 413 or 415). */
    data class Rejected(val error: ApiErrorDto) : ApiOutcome<Nothing>

    data class Failed(val failure: RequestFailure) : ApiOutcome<Nothing>
}

/** Runs a Retrofit call and sorts its outcome, the same way for the real and the simulated API. */
class ApiCaller @Inject constructor(private val json: Json) {

    suspend fun <T> execute(call: suspend () -> Response<T>): ApiOutcome<T> = try {
        call().toOutcome()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: IOException) {
        ApiOutcome.Failed(RequestFailure.NETWORK)
    } catch (_: SerializationException) {
        ApiOutcome.Failed(RequestFailure.SERVER)
    } catch (@Suppress("TooGenericExceptionCaught") failure: RuntimeException) {
        // Any other failure of the HTTP stack is shown as a server error instead of crashing.
        Log.e(TAG, "Unexpected Core failure: ${failure.javaClass.name}")
        ApiOutcome.Failed(RequestFailure.SERVER)
    }

    private fun <T> Response<T>.toOutcome(): ApiOutcome<T> {
        val body = body()
        return when {
            isSuccessful && body != null -> ApiOutcome.Success(body, code())
            code() == HTTP_UNAUTHORIZED -> ApiOutcome.Failed(RequestFailure.SESSION_EXPIRED)
            code() == HTTP_TOO_MANY_REQUESTS -> ApiOutcome.Failed(RequestFailure.TOO_MANY_REQUESTS)
            code() in REFUSALS -> rejection()
            else -> ApiOutcome.Failed(RequestFailure.SERVER)
        }
    }

    // An unreadable error body is a server problem, not a refusal the user can fix.
    private fun <T> Response<T>.rejection(): ApiOutcome<T> = try {
        ApiOutcome.Rejected(json.decodeFromString<ApiErrorDto>(errorBody()?.string().orEmpty()))
    } catch (_: SerializationException) {
        ApiOutcome.Failed(RequestFailure.SERVER)
    }

    private companion object {
        const val TAG = "ApiCaller"
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val HTTP_PAYLOAD_TOO_LARGE = 413
        const val HTTP_UNSUPPORTED_MEDIA_TYPE = 415

        const val HTTP_FORBIDDEN = 403
        const val HTTP_GONE = 410

        // 413 and 415 answer a file the server refuses (too large, wrong type): the user can fix it. 403 is a
        // right the server withholds (CONTACT_NOT_AVAILABLE); 410 an expired import preview.
        val REFUSALS = setOf(
            HTTP_BAD_REQUEST,
            HTTP_FORBIDDEN,
            HTTP_NOT_FOUND,
            HTTP_CONFLICT,
            HTTP_GONE,
            HTTP_PAYLOAD_TOO_LARGE,
            HTTP_UNSUPPORTED_MEDIA_TYPE
        )
    }
}
