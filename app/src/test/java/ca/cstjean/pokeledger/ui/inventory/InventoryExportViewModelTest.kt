package ca.cstjean.pokeledger.ui.inventory

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.inventory.InventoryExportDownload
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.SerializationException
import okhttp3.ResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Response

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
class InventoryExportViewModelTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val test = TestServer(TestServer::emptySeed)
    private val mock = MockInventoryApi(test.json, test.server, latencyMillis = 0)
    private var offline = false
    private var failure: Exception? = null
    private val api = object : InventoryApi by mock {
        override suspend fun exportInventory(): Response<ResponseBody> {
            failure?.let { throw it }
            return if (offline) {
                throw IOException(
                    "Simulated network failure"
                )
            } else {
                mock.exportInventory()
            }
        }
    }
    private lateinit var viewModel: InventoryExportViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        viewModel = InventoryExportViewModel(InventoryExportDownload(api), context)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun cancellingThenRetryingWritesTheCompleteCsv() = runTest {
        test.signIn()
        val destination = File(context.cacheDir, "export-test.csv")
        destination.delete()

        preparePicker()
        viewModel.destination(null)
        assertEquals(ExportStatus.IDLE, viewModel.status.value)
        assertFalse(destination.exists())

        preparePicker()
        try {
            viewModel.destination(Uri.fromFile(destination))
            viewModel.status.first { it == ExportStatus.SAVED || it == ExportStatus.WRITE_FAILED }
            assertEquals(ExportStatus.SAVED, viewModel.status.value)
            val expected = checkNotNull(javaClass.getResource("/inventory/empty.csv")).readText()
            assertEquals(expected, destination.readText())
        } finally {
            destination.delete()
        }
    }

    @Test
    fun anInconsistentReadOrASessionChange_failsTheDownloadAndAllowsRetry() = runTest {
        test.signIn()
        listOf(
            SerializationException("Core changed or incomplete page"),
            CancellationException("Session changed")
        ).forEach {
            failure = it
            viewModel.prepare()
            viewModel.status.first { status -> status != ExportStatus.DOWNLOADING }
            assertEquals(ExportStatus.DOWNLOAD_FAILED, viewModel.status.value)
        }
        failure = null
        viewModel.prepare()
        viewModel.status.first { it != ExportStatus.DOWNLOADING }
        assertEquals(ExportStatus.READY, viewModel.status.value)
    }

    @Test
    fun networkAndWriteFailuresAllowRetry() = runTest {
        test.signIn()
        offline = true
        viewModel.prepare()
        viewModel.status.first { it != ExportStatus.DOWNLOADING }
        assertEquals(ExportStatus.DOWNLOAD_FAILED, viewModel.status.value)

        offline = false
        preparePicker()
        viewModel.destination(Uri.fromFile(File(context.cacheDir, "missing-directory/export.csv")))
        viewModel.status.first { it != ExportStatus.WRITING }
        assertEquals(ExportStatus.WRITE_FAILED, viewModel.status.value)

        preparePicker()
        viewModel.destination(null)
        assertEquals(ExportStatus.IDLE, viewModel.status.value)
    }

    private suspend fun preparePicker() {
        viewModel.prepare()
        viewModel.status.first { it != ExportStatus.DOWNLOADING }
        assertEquals(ExportStatus.READY, viewModel.status.value)
        viewModel.pickerOpened()
    }
}
