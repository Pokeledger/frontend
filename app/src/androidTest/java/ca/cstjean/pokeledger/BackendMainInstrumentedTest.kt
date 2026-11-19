package ca.cstjean.pokeledger

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.ui.AppTags
import ca.cstjean.pokeledger.ui.MainTab
import ca.cstjean.pokeledger.ui.addcard.AddCardTags
import ca.cstjean.pokeledger.ui.binders.BinderDetailTags
import ca.cstjean.pokeledger.ui.binders.BindersTags
import ca.cstjean.pokeledger.ui.card.CardDetailTags
import ca.cstjean.pokeledger.ui.catalogue.CatalogueTags
import ca.cstjean.pokeledger.ui.common.FilterTags
import ca.cstjean.pokeledger.ui.goals.GoalEditorTags
import ca.cstjean.pokeledger.ui.goals.GoalsTags
import ca.cstjean.pokeledger.ui.history.HistoryTags
import ca.cstjean.pokeledger.ui.inventory.InventoryTags
import ca.cstjean.pokeledger.ui.login.LoginTags
import ca.cstjean.pokeledger.ui.more.MoreTags
import ca.cstjean.pokeledger.ui.register.RegisterTags
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in UI journey on the local main stack, with the documented integration-set fixture. */
@RunWith(AndroidJUnit4::class)
class BackendMainInstrumentedTest {
    @get:Rule
    val activity = createAndroidComposeRule<MainActivity>()

    private fun count(tag: String) = try {
        activity.onAllNodesWithTag(tag).fetchSemanticsNodes().size
    } catch (_: IllegalStateException) {
        // Android can briefly have no resumed Compose root during an IME/window transition.
        0
    }

    private fun waitFor(vararg tags: String) {
        activity.waitUntil(WAIT_MILLIS) { tags.any { count(it) > 0 } }
    }

    @Test
    @Suppress("LongMethod") // One opt-in journey; screenshots contain only this fresh test account.
    fun realRegistrationCatalogAndInventoryKeepTheirExistingScreens() {
        val enabled = InstrumentationRegistry.getArguments().getString("backendMainIntegration")
        assumeTrue(
            "Explicit real-backend UI test required",
            enabled == "true" && !BuildConfig.MOCK_AUTH
        )
        activity.runOnUiThread {
            activity.activity.window.decorView.importantForAutofill =
                View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        waitFor(LoginTags.IDENTIFIER, AppTags.BOTTOM_BAR)
        if (count(AppTags.BOTTOM_BAR) > 0) {
            activity.onNodeWithTag(MainTab.MORE.tag).performClick()
            waitFor(MoreTags.SIGN_OUT)
            activity.onNodeWithTag(MoreTags.SIGN_OUT).performClick()
            waitFor(LoginTags.IDENTIFIER)
        }
        activity.onNodeWithTag(LoginTags.CREATE_ACCOUNT).performScrollTo().performClick()
        waitFor(RegisterTags.EMAIL)
        val name = "ui${UUID.randomUUID().toString().replace("-", "").take(NAME_DIGITS)}"
        val password = UUID.randomUUID().toString()
        activity.onNodeWithTag(RegisterTags.EMAIL).performTextInput("$name@example.test")
        activity.onNodeWithTag(RegisterTags.USERNAME).performTextInput(name)
        activity.onNodeWithTag(RegisterTags.PASSWORD).performTextInput(password)
        activity.onNodeWithTag(RegisterTags.PASSWORD_CONFIRMATION).performTextInput(password)
        activity.onNodeWithTag(RegisterTags.SUBMIT).performScrollTo().performClick()
        waitFor(AppTags.BOTTOM_BAR)
        waitFor(InventoryTags.EMPTY)
        val started = SystemClock.elapsedRealtime()
        activity.onNodeWithTag(MainTab.CATALOGUE.tag).performClick()
        waitFor(FilterTags.SET)
        activity.onNodeWithTag(FilterTags.SET).performScrollTo().performClick()
        activity.onNodeWithTag("${FilterTags.SET}_search").performTextInput("Integration")
        waitFor("${FilterTags.SET}_integration-set")
        Log.i("PokeLedgerTiming", "catalogMetadataMs=${SystemClock.elapsedRealtime() - started}")
        screenshot("catalogue-main")
        activity.onNodeWithTag("${FilterTags.SET}_search").performTextReplacement("")
        activity.runOnUiThread {
            activity.activity.getSystemService(
                InputMethodManager::class.java
            )
                .hideSoftInputFromWindow(activity.activity.window.decorView.windowToken, 0)
        }
        activity.waitForIdle()
        screenshot("extension-picker-main")
        activity.onNodeWithTag("${FilterTags.SET}_search").performTextInput("Integration")
        activity.onNodeWithTag("${FilterTags.SET}_integration-set").performClick()
        waitFor(CatalogueTags.card("integration-eevee"))
        activity.onNodeWithTag(CatalogueTags.card("integration-eevee")).performClick()
        waitFor(CardDetailTags.ADD)
        activity.onNodeWithTag(CardDetailTags.ADD).performScrollTo().performClick()
        waitFor(AddCardTags.CONFIRM)
        activity.onNodeWithTag(AddCardTags.QUANTITY).performTextReplacement("2")
        activity.onNodeWithTag(AddCardTags.CONFIRM).performScrollTo().performClick()
        waitFor(CardDetailTags.ADD)
        activity.onNodeWithTag(MainTab.COLLECTION.tag).performClick()
        waitFor(InventoryTags.card("integration-eevee"))
        activity.onNodeWithTag(InventoryTags.card("integration-eevee")).assertIsDisplayed()
        screenshot("inventory-main")
        verifyOtherTabsAndScan()
        activity.onNodeWithTag(MainTab.CATALOGUE.tag).performClick()
        waitFor(FilterTags.POKEMON)
        activity.onNodeWithTag(FilterTags.POKEMON).performScrollTo().performClick()
        activity.onNodeWithTag("${FilterTags.POKEMON}_input").performTextInput("133")
        activity.onNodeWithTag("${FilterTags.POKEMON}_apply").performClick()
        waitFor(CatalogueTags.card("integration-eevee"))
        screenshot("pokemon-number-main")
        activity.onNodeWithTag(FilterTags.SET).performScrollTo().performClick()
        activity.onNodeWithTag("${FilterTags.SET}_search").performTextInput("Jungle")
        screenshot("extension-search-main")
        activity.onNode(
            hasText("Jungle") and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        ).performScrollTo().performClick()
        activity.waitUntil(WAIT_MILLIS) {
            try {
                activity.onAllNodesWithText("Eevee").fetchSemanticsNodes().isNotEmpty()
            } catch (_: IllegalStateException) {
                false
            }
        }
        screenshot("searched-extension-main")
        activity.onNodeWithTag(FilterTags.POKEMON).performScrollTo().performClick()
        activity.onNodeWithTag("${FilterTags.POKEMON}_all").performClick()
        activity.waitUntil(WAIT_MILLIS) { count(CatalogueTags.LOADING) == 0 }
        activity.onNodeWithTag(
            CatalogueTags.LIST
        ).performScrollToNode(hasTestTag(CatalogueTags.MORE))
        val list = activity.onNodeWithTag(CatalogueTags.LIST)
        val firstPageRows =
            list.fetchSemanticsNode().config[SemanticsProperties.CollectionInfo].rowCount
        activity.onNodeWithTag(CatalogueTags.MORE).performClick()
        activity.waitUntil(WAIT_MILLIS) {
            try {
                list.fetchSemanticsNode().config[SemanticsProperties.CollectionInfo].rowCount >=
                    firstPageRows + PagedResult.PAGE_SIZE
            } catch (_: IllegalStateException) {
                false
            }
        }
        // The former footer is now the first new card: one move after the page has arrived.
        list.performScrollToIndex(firstPageRows - 1)
        Log.i("PokeLedgerTiming", "paginationVerifiedCopies=${2 * PagedResult.PAGE_SIZE}")
        screenshot("pagination-main")
        verifyGoalsLoading()
        activity.onNodeWithTag(MainTab.MORE.tag).performClick()
        waitFor(MoreTags.SIGN_OUT)
        activity.onNodeWithTag(MoreTags.SIGN_OUT).performClick()
        waitFor(LoginTags.IDENTIFIER)
    }

    private fun verifyOtherTabsAndScan() {
        var started = SystemClock.elapsedRealtime()
        activity.onNodeWithTag(InventoryTags.TAB_DUPLICATES).performClick()
        waitFor(InventoryTags.duplicateCard("integration-eevee"))
        waitFor(InventoryTags.SUMMARY)
        Log.i("PokeLedgerTiming", "duplicatesNonemptyMs=${SystemClock.elapsedRealtime() - started}")
        screenshot("duplicates-main")
        started = SystemClock.elapsedRealtime()
        activity.onNodeWithTag(InventoryTags.TAB_BINDERS).performClick()
        waitFor(BindersTags.EMPTY)
        Log.i("PokeLedgerTiming", "bindersEmptyMs=${SystemClock.elapsedRealtime() - started}")
        activity.onNodeWithTag(BindersTags.NEW).performClick()
        activity.onNodeWithTag(BindersTags.FORM_NAME).performTextInput("Classeur performance")
        activity.onNodeWithTag(BindersTags.FORM_SAVE).performClick()
        activity.waitUntil(WAIT_MILLIS) {
            activity.onAllNodes(hasText("Classeur performance")).fetchSemanticsNodes().isNotEmpty()
        }
        started = SystemClock.elapsedRealtime()
        activity.onNode(hasText("Classeur performance")).performClick()
        waitFor(BinderDetailTags.EMPTY)
        Log.i("PokeLedgerTiming", "binderDetailEmptyMs=${SystemClock.elapsedRealtime() - started}")
        screenshot("binder-empty-main")
        activity.onNodeWithTag(MainTab.MORE.tag).performClick()
        waitFor(MoreTags.HISTORY)
        started = SystemClock.elapsedRealtime()
        activity.onNodeWithTag(MoreTags.HISTORY).performClick()
        waitFor(HistoryTags.LIST)
        val historyEvent = SemanticsMatcher("history event") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("history_event_") == true
        }
        activity.waitUntil(WAIT_MILLIS) {
            activity.onAllNodes(historyEvent).fetchSemanticsNodes().isNotEmpty()
        }
        Log.i("PokeLedgerTiming", "historyDemoMs=${SystemClock.elapsedRealtime() - started}")
        screenshot("history-demo-main")
        activity.onNodeWithTag(HistoryTags.BACK).performClick()
        val api = EntryPointAccessors.fromApplication(
            activity.activity.applicationContext,
            TimingApis::class.java
        ).catalog()
        (api as CoreV1CatalogApi).invalidateSnapshot()
        runBlocking(Dispatchers.IO) {
            started = SystemClock.elapsedRealtime()
            val first = api.matchCards(
                name = "Eevee",
                pokedexNumber = 133,
                page = 1,
                pageSize = 10
            ).body()!!
            assertTrue(first.items.isNotEmpty() && first.items.size <= 10)
            assertTrue(
                first.items.all {
                    "eevee" in it.name.lowercase() ||
                        133 in it.nationalPokedexNumbers
                }
            )
            Log.i(
                "PokeLedgerTiming",
                "scanCandidateColdMs=${SystemClock.elapsedRealtime() - started}"
            )
            started = SystemClock.elapsedRealtime()
            val second = api.matchCards(
                name = "Eevee",
                pokedexNumber = 133,
                page = 2,
                pageSize = 10
            ).body()!!
            assertTrue(first.items.none { a -> second.items.any { it.id == a.id } })
            Log.i(
                "PokeLedgerTiming",
                "scanCandidateNextMs=${SystemClock.elapsedRealtime() - started}"
            )
        }
    }

    /** A nonempty goal with a missing copy; polling never moves the list. */
    private fun verifyGoalsLoading() {
        val card = "integration-eevee"
        activity.onNodeWithTag(MainTab.GOALS.tag).performClick()
        waitFor(GoalsTags.EMPTY)
        activity.onNodeWithTag(GoalsTags.CREATE).performClick()
        waitFor(GoalEditorTags.NEXT)
        activity.onNodeWithTag(GoalEditorTags.NEXT).performClick()
        waitFor(GoalEditorTags.NAME)
        activity.onNodeWithTag(GoalEditorTags.NAME).performTextInput("Objectif performance")
        activity.onNodeWithTag(GoalEditorTags.NEXT).performClick()
        waitFor(GoalEditorTags.ADD_CARDS)
        activity.onNodeWithTag(GoalEditorTags.ADD_CARDS).performClick()
        waitFor(CatalogueTags.SEARCH)
        activity.onNodeWithTag(CatalogueTags.SEARCH).performTextInput("Integration Eevee")
        waitFor(CatalogueTags.card(card))
        activity.onNodeWithTag(CatalogueTags.card(card)).performClick()
        waitFor(GoalEditorTags.SHEET_ADD)
        activity.onNodeWithTag(GoalEditorTags.SHEET_ADD).performClick()
        waitFor(GoalEditorTags.PICKER_ADDED)
        activity.onNodeWithTag(GoalEditorTags.PICKER_DONE).performClick()
        waitFor(GoalEditorTags.target(card))
        activity.onNodeWithTag(GoalEditorTags.fold(card)).performClick()
        activity.onNodeWithTag(GoalEditorTags.quantity(card)).performTextReplacement("3")
        activity.onNodeWithTag(GoalEditorTags.SAVE).performClick()
        waitFor(GoalsTags.NOTICE)
        waitForGoalStrip()
        measureGoalsReopening()
    }

    /** Opt-in continuation on the fresh integration account left by the main journey. */
    @Test
    fun existingIntegrationGoalLoads() {
        assumeTrue(
            InstrumentationRegistry.getArguments().getString(
                "backendMainGoalContinuation"
            ) == "true" &&
                !BuildConfig.MOCK_AUTH
        )
        waitFor(AppTags.BOTTOM_BAR)
        val started = SystemClock.elapsedRealtime()
        activity.onNodeWithTag(MainTab.GOALS.tag).performClick()
        waitForGoalStrip()
        Log.i("PokeLedgerTiming", "goalsColdNonemptyMs=${SystemClock.elapsedRealtime() - started}")
        measureGoalsReopening()
        activity.onNodeWithTag(MainTab.MORE.tag).performClick()
        waitFor(MoreTags.SIGN_OUT)
        activity.onNodeWithTag(MoreTags.SIGN_OUT).performClick()
        waitFor(LoginTags.IDENTIFIER)
    }

    private fun measureGoalsReopening() {
        activity.onNodeWithTag(MainTab.COLLECTION.tag).performClick()
        val started = SystemClock.elapsedRealtime()
        activity.onNodeWithTag(MainTab.GOALS.tag).performClick()
        waitForGoalStrip()
        Log.i("PokeLedgerTiming", "goalsNonemptyMs=${SystemClock.elapsedRealtime() - started}")
        screenshot("goals-main")
    }

    private fun waitForGoalStrip() {
        val matcher = SemanticsMatcher("goal item") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("goals_item_") == true
        }
        activity.waitUntil(WAIT_MILLIS) {
            activity.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
        val item = activity.onAllNodes(matcher).fetchSemanticsNodes().first()
        val id = item.config[SemanticsProperties.TestTag].removePrefix("goals_item_")
        waitFor(GoalsTags.stripCard(id, "integration-eevee"))
        activity.waitUntil(WAIT_MILLIS) {
            activity.onAllNodes(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    ProgressBarRangeInfo.Indeterminate
                )
            ).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun screenshot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val folder =
            File(instrumentation.targetContext.getExternalFilesDir(null), "integration-screens")
        folder.mkdirs()
        File(folder, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it)
        }
        bitmap.recycle()
    }

    private companion object {
        const val WAIT_MILLIS = 60_000L
        const val NAME_DIGITS = 12
        const val PNG_QUALITY = 100
    }
}
