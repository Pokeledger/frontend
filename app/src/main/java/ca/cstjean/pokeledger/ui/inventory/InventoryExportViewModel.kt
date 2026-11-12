package ca.cstjean.pokeledger.ui.inventory

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.data.inventory.InventoryExportDownload
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class ExportStatus {
    IDLE,
    DOWNLOADING,
    READY,
    PICKING,
    WRITING,
    SAVED,
    DOWNLOAD_FAILED,
    WRITE_FAILED,
    PICKER_FAILED;

    val busy: Boolean
        get() = when (this) {
            DOWNLOADING, READY, PICKING, WRITING -> true
            else -> false
        }
}

@HiltViewModel
class InventoryExportViewModel @Inject constructor(
    private val exporter: InventoryExportDownload,
    @ApplicationContext context: Context
) : ViewModel() {
    private val resolver = context.contentResolver
    private val mutableStatus = MutableStateFlow(ExportStatus.IDLE)
    internal val status = mutableStatus.asStateFlow()
    private var download: ByteArray? = null

    internal fun prepare() {
        if (status.value.busy) return
        mutableStatus.value = ExportStatus.DOWNLOADING
        viewModelScope.launch {
            download = exporter.fetch()
            mutableStatus.value =
                if (download == null) ExportStatus.DOWNLOAD_FAILED else ExportStatus.READY
        }
    }

    internal fun pickerOpened() {
        mutableStatus.value = ExportStatus.PICKING
    }

    internal fun pickerFailed() {
        download = null
        mutableStatus.value = ExportStatus.PICKER_FAILED
    }

    internal fun destination(uri: Uri?) {
        val bytes = download
        download = null
        if (uri == null) {
            mutableStatus.value = ExportStatus.IDLE
            return
        }
        mutableStatus.value = ExportStatus.WRITING
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                var complete = false
                try {
                    if (bytes != null) {
                        resolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                            ?: throw IOException("Document provider returned no output stream")
                        ensureActive()
                        complete = true
                    }
                } catch (_: IOException) {
                    // The provider may already have created the document.
                } catch (_: SecurityException) {
                    // Permission can be revoked after the picker returns.
                } catch (_: IllegalArgumentException) {
                    // The provider may reject the document URI or the requested mode.
                } finally {
                    if (!complete) resolver.deleteIncompleteExport(uri)
                }
                complete
            }
            mutableStatus.value = if (saved) ExportStatus.SAVED else ExportStatus.WRITE_FAILED
        }
    }
}

private fun ContentResolver.deleteIncompleteExport(uri: Uri) {
    // Some providers do not support deleting a document. In that case the UI still reports failure.
    runCatching { DocumentsContract.deleteDocument(this, uri) }
}
