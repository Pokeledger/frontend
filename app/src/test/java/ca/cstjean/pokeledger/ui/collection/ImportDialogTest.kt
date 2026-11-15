package ca.cstjean.pokeledger.ui.collection

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.collection.CollectionToolsRepository
import ca.cstjean.pokeledger.domain.collection.ImportConfirmResult
import ca.cstjean.pokeledger.domain.collection.ImportPreview
import ca.cstjean.pokeledger.domain.collection.ImportPreviewResult
import ca.cstjean.pokeledger.domain.collection.ImportPreviewSummary
import ca.cstjean.pokeledger.domain.collection.ImportRow
import ca.cstjean.pokeledger.domain.collection.ImportRowStatus
import ca.cstjean.pokeledger.domain.collection.ImportSummary
import ca.cstjean.pokeledger.domain.collection.StatisticsResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** « Importer » is a dialog, like « Exporter »: explanation, preview, confirmation, result. */
@RunWith(AndroidJUnit4::class)
class ImportDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val preview = ImportPreview(
        id = "i1",
        revision = 1,
        expiresAt = Instant.parse("2026-11-13T22:00:00Z"),
        rows = listOf(
            ImportRow(
                2,
                null,
                Finish.HOLO,
                1,
                null,
                null,
                ImportRowStatus.UNRECOGNIZED,
                "CARD_NOT_FOUND"
            )
        ),
        summary = ImportPreviewSummary(0, 1, 0, 0)
    )

    private var previewResult: ImportPreviewResult = ImportPreviewResult.Success(preview)
    private var confirmResult: ImportConfirmResult = ImportConfirmResult.Success(
        ImportSummary(0, 0, 0, 1)
    )
    private val repository = object : CollectionToolsRepository {
        var confirmed = 0

        override suspend fun preview(fileName: String, content: ByteArray) = previewResult

        override suspend fun confirm(preview: ImportPreview): ImportConfirmResult {
            confirmed++
            return confirmResult
        }

        override suspend fun statistics(setId: String?, rarity: String?, finish: Finish?) =
            StatisticsResult.Failed(RequestFailure.SERVER)
    }

    @Test
    fun aPartialImport_onlyOffersToClose_andAsksToCheckTheInventory() {
        val vm = ImportViewModel(repository)
        composeRule.setContent { PokeLedgerTheme { ImportButton(vm) } }
        composeRule.onNodeWithTag(ImportTags.OPEN).performClick()
        composeRule.runOnIdle { vm.fileChosen("cards.csv", byteArrayOf(1)) }
        composeRule.onNodeWithTag(ImportTags.CONFIRM).assertExists()
        composeRule.runOnIdle {
            confirmResult = ImportConfirmResult.Partial
            vm.confirm()
        }
        composeRule.onNodeWithTag(ImportTags.CLOSE_AFTER).assertExists()
        composeRule.onNodeWithText("Vérifiez votre inventaire", substring = true).assertExists()
        composeRule.onNodeWithTag(ImportTags.CONFIRM).assertDoesNotExist()
        composeRule.onNodeWithTag(ImportTags.PREVIEW_AGAIN).assertDoesNotExist()
        assertEquals(ImportProblem.PARTIAL, vm.state.value.problem)
        assertNull(vm.state.value.preview)
        assertNull(vm.state.value.result)
        composeRule.runOnIdle { vm.confirm() }
        assertEquals(1, repository.confirmed)
    }

    @Test
    fun rejectedFilesAndExpiredPreviewsNeverShowASuccess() {
        val vm = ImportViewModel(repository)
        composeRule.setContent { PokeLedgerTheme { ImportButton(vm) } }
        composeRule.onNodeWithTag(ImportTags.OPEN).performClick()
        composeRule.runOnIdle { vm.fileChosen("bad.csv", null) }
        composeRule.onNodeWithTag(ImportTags.PROBLEM).assertExists()
        assertEquals(ImportProblem.UNREADABLE, vm.state.value.problem)
        val refusals = listOf(
            ImportPreviewResult.TooLarge to ImportProblem.TOO_LARGE,
            ImportPreviewResult.UnsupportedFormat to ImportProblem.UNSUPPORTED,
            ImportPreviewResult.Invalid to ImportProblem.INVALID
        )
        for ((result, problem) in refusals) {
            composeRule.runOnIdle {
                previewResult = result
                vm.fileChosen("bad.csv", byteArrayOf(1))
            }
            composeRule.onNodeWithTag(ImportTags.PROBLEM).assertExists()
            assertEquals(problem, vm.state.value.problem)
            assertNull(vm.state.value.preview)
        }
        composeRule.runOnIdle {
            previewResult = ImportPreviewResult.Failed(RequestFailure.NETWORK)
            vm.preview()
        }
        composeRule.waitForIdle()
        assertEquals(RequestFailure.NETWORK, vm.state.value.failure)
        for ((result, problem) in listOf(
            ImportConfirmResult.Stale to ImportProblem.STALE,
            ImportConfirmResult.Expired to ImportProblem.EXPIRED
        )) {
            composeRule.runOnIdle {
                previewResult = ImportPreviewResult.Success(preview)
                vm.preview()
            }
            composeRule.onNodeWithTag(ImportTags.CONFIRM).assertExists()
            composeRule.runOnIdle {
                confirmResult = result
                vm.confirm()
            }
            composeRule.onNodeWithTag(ImportTags.PREVIEW_AGAIN).assertExists()
            assertEquals(problem, vm.state.value.problem)
            assertNull(vm.state.value.preview)
            assertNull(vm.state.value.result)
        }
        composeRule.runOnIdle { vm.preview() }
        composeRule.onNodeWithTag(ImportTags.CONFIRM).assertExists()
        composeRule.runOnIdle {
            confirmResult = ImportConfirmResult.Failed(RequestFailure.NETWORK)
            vm.confirm()
        }
        composeRule.waitForIdle()
        assertEquals(preview, vm.state.value.preview)
        assertNull(vm.state.value.result)
    }

    @Test
    fun theDialog_explains_previews_confirms_andForgetsTheFileWhenClosed() {
        val viewModel = ImportViewModel(repository)
        composeRule.setContent { PokeLedgerTheme { ImportButton(viewModel) } }

        composeRule.onNodeWithTag(ImportTags.OPEN).performClick()
        composeRule.onNodeWithTag(ImportTags.CHOOSE).assertIsDisplayed()

        composeRule.runOnIdle { viewModel.fileChosen("mine.csv", "x".toByteArray()) }
        composeRule.onNodeWithTag(ImportTags.SUMMARY).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Non reconnue : carte inconnue de PokeLedger"
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(ImportTags.CONFIRM).performClick()
        composeRule.onNodeWithTag(ImportTags.RESULT).assertIsDisplayed()
        assertEquals(1, repository.confirmed)

        composeRule.onNodeWithText("Fermer").performClick()
        composeRule.onNodeWithTag(ImportTags.RESULT).assertDoesNotExist()
        composeRule.runOnIdle { assertNull(viewModel.state.value.fileName) }
    }
}
