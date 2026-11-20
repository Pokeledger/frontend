package ca.cstjean.pokeledger.ui.collection

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SharedSets
import ca.cstjean.pokeledger.domain.collection.CollectionStatistics
import ca.cstjean.pokeledger.domain.collection.CollectionToolsRepository
import ca.cstjean.pokeledger.domain.collection.ImportConfirmResult
import ca.cstjean.pokeledger.domain.collection.ImportPreview
import ca.cstjean.pokeledger.domain.collection.ImportPreviewResult
import ca.cstjean.pokeledger.domain.collection.RarityStatistic
import ca.cstjean.pokeledger.domain.collection.SetStatistic
import ca.cstjean.pokeledger.domain.collection.StatisticsResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StatisticsRouteTest {
    @get:Rule val compose = createComposeRule()
    private var result: StatisticsResult = StatisticsResult.Failed(RequestFailure.NETWORK)
    private val filters = mutableListOf<Triple<String?, String?, Finish?>>()
    private val repository = object : CollectionToolsRepository {
        override suspend fun preview(fileName: String, content: ByteArray): ImportPreviewResult =
            error("unused")
        override suspend fun confirm(preview: ImportPreview): ImportConfirmResult = error("unused")
        override suspend fun statistics(
            setId: String?,
            rarity: String?,
            finish: Finish?
        ): StatisticsResult {
            filters += Triple(setId, rarity, finish)
            return result
        }
    }

    @Test fun retryAndFiltersUseServerTotalsIncludingSecretProgress() {
        val vm = StatisticsViewModel(repository, SharedSets(FakeCatalogRepository()))
        compose.setContent { PokeLedgerTheme { StatisticsRoute(vm, {}) } }
        compose.waitForIdle()
        compose.onNodeWithTag("statistics_error").assertExists()
        val totals = CollectionStatistics(
            5,
            2,
            3,
            2,
            listOf(RarityStatistic("Rare", 3, 1), RarityStatistic(null, 2, 1)),
            listOf(SetStatistic("set", "Extension", GoalProgress(1, 2), GoalProgress(0, 1)))
        )
        compose.runOnIdle {
            result = StatisticsResult.Success(totals)
            vm.load()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("statistics_content").assertExists()
        assertEquals(totals, vm.state.value.statistics)
        compose.runOnIdle {
            vm.changeSet("set")
            vm.changeRarity("Rare")
            vm.changeFinish(Finish.HOLO)
        }
        compose.waitForIdle()
        assertEquals(Triple("set", "Rare", Finish.HOLO), filters.last())
        compose.runOnIdle {
            result =
                StatisticsResult.Success(totals.copy(byRarity = emptyList(), sets = emptyList()))
            vm.changeSet(null)
        }
        compose.waitForIdle()
        assertEquals(emptyList<RarityStatistic>(), vm.state.value.statistics?.byRarity)
        compose.runOnIdle {
            result = StatisticsResult.Failed(RequestFailure.NETWORK)
            vm.changeFinish(Finish.REVERSE)
        }
        compose.waitForIdle()
        compose.onNodeWithTag("statistics_content").assertDoesNotExist()
        compose.onNodeWithTag("statistics_retry").assertExists()
        assertEquals(null, vm.state.value.statistics)
        compose.runOnIdle {
            result = StatisticsResult.Success(totals)
            vm.load()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("statistics_content").assertExists()
        // A failed refresh with unchanged criteria must also expose the error and retry.
        compose.runOnIdle {
            result = StatisticsResult.Failed(RequestFailure.SERVER)
            vm.load()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("statistics_content").assertDoesNotExist()
        compose.onNodeWithTag("statistics_retry").assertExists()
    }
}
