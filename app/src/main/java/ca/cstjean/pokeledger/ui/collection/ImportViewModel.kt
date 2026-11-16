package ca.cstjean.pokeledger.ui.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.collection.CollectionToolsRepository
import ca.cstjean.pokeledger.domain.collection.ImportConfirmResult
import ca.cstjean.pokeledger.domain.collection.ImportPreview
import ca.cstjean.pokeledger.domain.collection.ImportPreviewResult
import ca.cstjean.pokeledger.domain.collection.ImportSummary
import ca.cstjean.pokeledger.domain.common.RequestFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why the import cannot go on; the screen offers a new file or a new preview. */
enum class ImportProblem { TOO_LARGE, UNSUPPORTED, INVALID, STALE, EXPIRED, UNREADABLE, PARTIAL }

data class ImportUiState(
    val fileName: String? = null,
    val isPreviewing: Boolean = false,
    val preview: ImportPreview? = null,
    val isConfirming: Boolean = false,
    val result: ImportSummary? = null,
    val problem: ImportProblem? = null,
    val failure: RequestFailure? = null
)

/**
 * Import of a CSV (N2.1–N2.2): the file is previewed first (recognized and refused lines, quantities before and
 * after), then applied once on « Confirmer ». A second tap while confirming is ignored; a stale or expired preview
 * asks for a new one, sent from the same file. The import adds copies, it never replaces the inventory.
 */
@HiltViewModel
class ImportViewModel @Inject constructor(private val repository: CollectionToolsRepository) :
    ViewModel() {
    private val mutableState = MutableStateFlow(ImportUiState())
    val state: StateFlow<ImportUiState> = mutableState.asStateFlow()
    private var content: ByteArray? = null

    fun fileChosen(name: String, bytes: ByteArray?) {
        content = bytes
        if (bytes == null) {
            mutableState.value = ImportUiState(fileName = name, problem = ImportProblem.UNREADABLE)
        } else {
            mutableState.value = ImportUiState(fileName = name)
            preview()
        }
    }

    /** Forgets the file and what the server answered (the dialog is closed). */
    fun reset() {
        if (mutableState.value.isConfirming) return
        content = null
        mutableState.value = ImportUiState()
    }

    /** Sends the same file again for a new preview (after a stale or expired one, or a failure). */
    fun preview() {
        val bytes = content
        val name = mutableState.value.fileName
        val busy = mutableState.value.isPreviewing || mutableState.value.isConfirming
        if (bytes == null || name == null || busy) return
        viewModelScope.launch {
            mutableState.update {
                it.copy(isPreviewing = true, preview = null, problem = null, failure = null)
            }
            val result = repository.preview(name, bytes)
            mutableState.update {
                when (result) {
                    is ImportPreviewResult.Success -> it.copy(
                        isPreviewing = false,
                        preview = result.preview
                    )

                    ImportPreviewResult.TooLarge -> it.copy(
                        isPreviewing = false,
                        problem = ImportProblem.TOO_LARGE
                    )

                    ImportPreviewResult.UnsupportedFormat ->
                        it.copy(isPreviewing = false, problem = ImportProblem.UNSUPPORTED)

                    ImportPreviewResult.Invalid -> it.copy(
                        isPreviewing = false,
                        problem = ImportProblem.INVALID
                    )

                    is ImportPreviewResult.Failed -> it.copy(
                        isPreviewing = false,
                        failure = result.failure
                    )
                }
            }
        }
    }

    fun confirm() {
        val current = mutableState.value
        val preview = current.preview ?: return
        if (current.isConfirming || current.result != null) return
        viewModelScope.launch {
            mutableState.update { it.copy(isConfirming = true, problem = null, failure = null) }
            val result = repository.confirm(preview)
            mutableState.update {
                when (result) {
                    is ImportConfirmResult.Success -> it.copy(
                        isConfirming = false,
                        result = result.summary
                    )

                    ImportConfirmResult.Stale ->
                        it.copy(isConfirming = false, preview = null, problem = ImportProblem.STALE)

                    ImportConfirmResult.Expired ->
                        it.copy(
                            isConfirming = false,
                            preview = null,
                            problem = ImportProblem.EXPIRED
                        )

                    // Some lines may be in the inventory already: no preview is left to confirm again.
                    ImportConfirmResult.Partial ->
                        it.copy(
                            isConfirming = false,
                            preview = null,
                            problem = ImportProblem.PARTIAL
                        )

                    // The answer may be lost after the server applied it: confirming the same preview again is
                    // safe (the server answers the same result without adding again, N2.2).
                    is ImportConfirmResult.Failed -> it.copy(
                        isConfirming = false,
                        failure = result.failure
                    )
                }
            }
        }
    }
}

object ImportTags {
    const val CHOOSE = "import_choose"
    const val SUMMARY = "import_summary"
    const val ROW = "import_row"
    const val CONFIRM = "import_confirm"
    const val RESULT = "import_result"
    const val PROBLEM = "import_problem"
    const val PREVIEW_AGAIN = "import_preview_again"
    const val OPEN = "import_open"
    const val CLOSE_AFTER = "import_close_after"
}
