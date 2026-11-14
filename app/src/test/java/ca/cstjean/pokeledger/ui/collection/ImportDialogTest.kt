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

    private val repository = object : CollectionToolsRepository {
        var confirmed = 0

        override suspend fun preview(fileName: String, content: ByteArray) =
            ImportPreviewResult.Success(preview)

        override suspend fun confirm(preview: ImportPreview): ImportConfirmResult {
            confirmed++
            return ImportConfirmResult.Success(ImportSummary(0, 0, 0, 1))
        }

        override suspend fun statistics(setId: String?, rarity: String?, finish: Finish?) =
            StatisticsResult.Failed(RequestFailure.SERVER)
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
