package ca.cstjean.pokeledger.data.inventory

import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_OK
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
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
    } catch (_: IOException) {
        null
    }
}
