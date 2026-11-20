package ca.cstjean.pokeledger.ui.collection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.catalog.SharedSets
import ca.cstjean.pokeledger.domain.collection.CollectionStatistics
import ca.cstjean.pokeledger.domain.collection.CollectionToolsRepository
import ca.cstjean.pokeledger.domain.collection.StatisticsResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import ca.cstjean.pokeledger.ui.common.CardFilterActions
import ca.cstjean.pokeledger.ui.common.CardFilterRow
import ca.cstjean.pokeledger.ui.common.CardFilterValues
import ca.cstjean.pokeledger.ui.common.DetailRow
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.GoalProgressBar
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.rarityLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StatisticsUiState(
    val setId: String? = null,
    val rarity: String? = null,
    val finish: Finish? = null,
    val sets: List<CardSet> = emptyList(),
    val statistics: CollectionStatistics? = null,
    val isLoading: Boolean = true,
    val failure: RequestFailure? = null
)

/**
 * Plus › Statistiques: counts of the whole collection filtered by extension, rarity and finish, read from
 * the server each time a filter changes; nothing is added up from the pages shown. No chart.
 */
@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val repository: CollectionToolsRepository,
    private val sharedSets: SharedSets
) : ViewModel() {
    private val mutableState = MutableStateFlow(StatisticsUiState())
    val state: StateFlow<StatisticsUiState> = mutableState.asStateFlow()
    private var job: Job? = null

    fun open() {
        load()
        viewModelScope.launch {
            (sharedSets.get() as? SetsResult.Success)?.let { result ->
                mutableState.update { it.copy(sets = result.sets) }
            }
        }
    }

    fun changeSet(setId: String?) = change { copy(setId = setId) }

    fun changeRarity(rarity: String?) = change { copy(rarity = rarity) }

    fun changeFinish(finish: Finish?) = change { copy(finish = finish) }

    fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true, failure = null) }
            val current = mutableState.value
            when (
                val result = repository.statistics(
                    current.setId,
                    current.rarity,
                    current.finish
                )
            ) {
                is StatisticsResult.Success -> mutableState.update {
                    it.copy(statistics = result.statistics, isLoading = false)
                }

                is StatisticsResult.Failed -> mutableState.update {
                    it.copy(isLoading = false, failure = result.failure)
                }
            }
        }
    }

    private fun change(update: StatisticsUiState.() -> StatisticsUiState) {
        mutableState.update { update(it).copy(statistics = null) }
        load()
    }
}

@Composable
fun StatisticsRoute(viewModel: StatisticsViewModel, onBack: () -> Unit) {
    LaunchedEffect(viewModel) { viewModel.open() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(
            rememberScrollState()
        ).padding(bottom = 16.dp)
    ) {
        ScreenTitle(stringResource(R.string.statistics_title), onBack = onBack)
        CardFilterRow(
            values = CardFilterValues(
                sets = state.sets,
                setId = state.setId,
                rarity = state.rarity,
                finish = state.finish
            ),
            actions = CardFilterActions(
                onSet = viewModel::changeSet,
                onRarity = viewModel::changeRarity,
                onFinish = viewModel::changeFinish
            )
        )
        val statistics = state.statistics
        val failure = state.failure
        when {
            failure != null ->
                FailureWithRetry(failure, viewModel::load, "statistics_error", "statistics_retry")

            statistics == null -> LoadingLine(
                stringResource(R.string.trades_loading),
                "statistics_loading"
            )

            else -> StatisticsContent(statistics, state.isLoading)
        }
    }
}

@Composable
private fun StatisticsContent(statistics: CollectionStatistics, refreshing: Boolean) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp).testTag("statistics_content"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (refreshing) {
            LoadingLine(
                stringResource(R.string.trades_loading),
                "statistics_refreshing"
            )
        }
        DetailRow(stringResource(R.string.statistics_copies), statistics.copies.toString())
        DetailRow(stringResource(R.string.statistics_distinct), statistics.distinctCards.toString())
        DetailRow(stringResource(R.string.statistics_references), statistics.references.toString())
        DetailRow(stringResource(R.string.statistics_duplicates), statistics.duplicates.toString())
        Heading(R.string.statistics_by_rarity)
        if (statistics.byRarity.isEmpty()) Text(stringResource(R.string.statistics_empty))
        statistics.byRarity.forEach { line ->
            DetailRow(
                line.rarity?.let { rarityLabel(it) }
                    ?: stringResource(R.string.statistics_rarity_unknown),
                listOf(
                    pluralStringResource(
                        R.plurals.statistics_rarity_copies,
                        line.copies.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                        line.copies
                    ),
                    pluralStringResource(
                        R.plurals.statistics_rarity_cards,
                        line.distinctCards,
                        line.distinctCards
                    )
                ).joinToString(" · ")
            )
        }
        Heading(R.string.statistics_sets)
        Text(
            stringResource(R.string.statistics_sets_rule),
            style = MaterialTheme.typography.bodySmall
        )
        if (statistics.sets.isEmpty()) Text(stringResource(R.string.statistics_sets_unknown))
        statistics.sets.forEach { set ->
            Text(set.setName, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            ProgressLine(stringResource(R.string.statistics_base), set.base)
            set.secret?.let { ProgressLine(stringResource(R.string.statistics_secret), it) }
        }
    }
}

@Composable
private fun ProgressLine(label: String, progress: GoalProgress) {
    Text(stringResource(R.string.statistics_progress, label, progress.completed, progress.total))
    GoalProgressBar(if (progress.total == 0) 0f else progress.completed.toFloat() / progress.total)
}

@Composable
private fun Heading(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp)
    )
}
