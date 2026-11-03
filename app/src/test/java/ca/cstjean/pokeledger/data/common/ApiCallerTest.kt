package ca.cstjean.pokeledger.data.common

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.common.RequestFailure
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Response

// Robolectric: an unexpected failure is logged with android.util.Log.
@RunWith(AndroidJUnit4::class)
class ApiCallerTest {
    private val caller = ApiCaller(NetworkModule.json())

    private fun error(code: Int, body: String): Response<String> =
        Response.error(code, body.toResponseBody("application/json".toMediaType()))

    @Test
    fun aSuccessWithoutABody_isAServerProblem() = runTest {
        val outcome = caller.execute { Response.success<String>(200, null) }

        assertEquals(ApiOutcome.Failed(RequestFailure.SERVER), outcome)
    }

    @Test
    fun aSuccessWithABody_keepsItAndItsStatus() = runTest {
        assertEquals(ApiOutcome.Success("x", 201), caller.execute { Response.success(201, "x") })
    }

    @Test
    fun anUnexpectedStackFailure_isAServerProblem() = runTest {
        val outcome = caller.execute<String> { throw IllegalStateException("boom") }

        assertEquals(ApiOutcome.Failed(RequestFailure.SERVER), outcome)
    }

    @Test
    fun anIoFailure_isANetworkProblem() = runTest {
        val outcome = caller.execute<String> { throw IOException("down") }

        assertEquals(ApiOutcome.Failed(RequestFailure.NETWORK), outcome)
    }

    @Test
    fun aCancellation_isNotSwallowed() = runTest {
        try {
            caller.execute<String> { throw CancellationException("stop") }
            fail("The cancellation must propagate")
        } catch (_: CancellationException) {
            // expected
        }
    }

    @Test
    fun otherStatuses_areSortedAsServerProblems() = runTest {
        assertEquals(ApiOutcome.Failed(RequestFailure.SERVER), caller.execute { error(503, "") })
        assertEquals(ApiOutcome.Failed(RequestFailure.SERVER), caller.execute { error(400, "{") })
    }
}
