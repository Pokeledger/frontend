package ca.cstjean.pokeledger.data.inventory

import android.util.Log
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_OK
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class InventoryExportDownload @Inject constructor(private val api: InventoryApi) {
    suspend fun fetch(): ByteArray? = try {
        withContext(Dispatchers.IO) {
            val response = api.exportInventory()
            response.errorBody()?.close()
            response.body()?.use { body ->
                val type = body.contentType()
                if (response.code() == HTTP_OK && type?.type == "text" && type.subtype == "csv") {
                    body.bytes().takeIf { it.isNotEmpty() }
                } else {
                    null
                }
            }
        }
    } catch (_: CancellationException) {
        // A real cancellation goes on; a read stopped by a session change is a failed download.
        currentCoroutineContext().ensureActive()
        null
    } catch (_: IOException) {
        null
    } catch (@Suppress("TooGenericExceptionCaught") failure: RuntimeException) {
        // An inconsistent page read (the inventory changed meanwhile) or any other failure of the
        // HTTP stack: the export fails instead of crashing.
        Log.w(TAG, "Export failed: ${failure.javaClass.name}")
        null
    }

    private companion object {
        const val TAG = "InventoryExport"
    }
}
