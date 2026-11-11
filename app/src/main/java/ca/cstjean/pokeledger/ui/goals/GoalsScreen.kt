@file:Suppress("TooManyFunctions") // A Compose screen: one small composable per part.

package ca.cstjean.pokeledger.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import ca.cstjean.pokeledger.domain.goals.GoalSummary
import ca.cstjean.pokeledger.domain.goals.MissingCard
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.GoalProgressBar
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PillButton
import ca.cstjean.pokeledger.ui.common.PriorityPill
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import kotlinx.coroutines.delay

/** Test tags of the goals list. */
object GoalsTags {
    const val CREATE = "goals_create"
    const val LOADING = "goals_loading"
    const val EMPTY = "goals_empty"
    const val ERROR = "goals_error"
    const val RETRY = "goals_retry"
    const val NOTICE = "goals_notice"
    const val MISSING = "goals_missing"
    const val REFRESH = "goals_refresh"
    const val MISSING_NONE = "goals_missing_none"
    const val MISSING_ERROR = "goals_missing_error"
    const val DELETE_DIALOG = "goals_delete_dialog"
    const val DELETE_CONFIRM = "goals_delete_confirm"
    const val DELETE_CANCEL = "goals_delete_cancel"
    const val DELETE_ERROR = "goals_delete_error"

    fun item(id: String) = "goals_item_$id"

    fun percent(id: String) = "goals_percent_$id"

    fun edit(id: String) = "goals_edit_$id"

    fun delete(id: String) = "goals_delete_$id"

    fun missing(cardId: String) = "goals_missing_$cardId"
    fun complete(id: String) = "goals_complete_$id"
    fun copies(id: String) = "goals_copies_$id"
    fun secret(id: String) = "goals_secret_$id"
}

/** Callbacks of [GoalsScreen], grouped so the screen stays independent from the ViewModel. */
data class GoalsActions(
    val onCreate: () -> Unit = {},
    val onEdit: (GoalSummary) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onPullToRefresh: () -> Unit = {},
    val onAskDelete: (GoalSummary) -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onCancelDelete: () -> Unit = {},
    val onDismissNotice: () -> Unit = {}
)

/**
 * The goals list bound to [GoalsViewModel]. The caller reads it again each time it is shown, so a change,
 * and the progress after a card was added, are visible once the server has them.
 */
@Composable
fun GoalsRoute(viewModel: GoalsViewModel, onCreate: () -> Unit, onEdit: (GoalSummary) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    GoalsScreen(
        state = state,
        actions = GoalsActions(
            onCreate = onCreate,
            onEdit = onEdit,
            onRetry = viewModel::refresh,
            onPullToRefresh = viewModel::pullToRefresh,
            onAskDelete = viewModel::askDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onCancelDelete = viewModel::cancelDelete,
            onDismissNotice = viewModel::dismissNotice
        )
    )
}

/** « Objectifs » of the Évoli mock-up: the goals and their progress, then the missing cards. */
@Composable
fun GoalsScreen(state: GoalsUiState, actions: GoalsActions, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenTitle(
                text = stringResource(R.string.goals_title),
                action = {
                    PillButton(
                        text = stringResource(R.string.goals_create),
                        onClick = actions.onCreate,
                        tag = GoalsTags.CREATE
                    )
                }
            )
            GoalsContent(state, actions)
        }
        // A pop-up over the list, not a banner that pushes it: it goes away by itself after 2 seconds.
        state.notice?.let { notice ->
            Notice(
                notice = notice,
                count = state.noticeCount,
                onDismiss = actions.onDismissNotice,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
    state.pendingDelete?.let { DeleteDialog(it, state, actions) }
}

/** How long the pop-up of a saved or deleted goal stays on screen. */
internal const val NOTICE_MILLIS = 2_000L

// Shown only after the server confirmed the change.
@Composable
private fun Notice(
    notice: GoalsNotice,
    count: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val text = when (notice) {
        GoalsNotice.SAVED -> R.string.goals_notice_saved
        GoalsNotice.DELETED -> R.string.goals_notice_deleted
    }
    LaunchedEffect(notice, count) {
        delay(NOTICE_MILLIS)
        onDismiss()
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 6.dp,
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 24.dp)
            .testTag(GoalsTags.NOTICE)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Text(
            text = stringResource(text),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun GoalsContent(state: GoalsUiState, actions: GoalsActions) {
    val failure = state.failure
    when {
        state.isLoading -> LoadingLine(stringResource(R.string.goals_loading), GoalsTags.LOADING)

        state.goals.isEmpty() && failure != null -> Pullable(state, actions) {
            FailureWithRetry(failure, actions.onRetry, GoalsTags.ERROR, GoalsTags.RETRY)
        }

        state.goals.isEmpty() -> Pullable(state, actions) {
            InfoPanel(
                title = stringResource(R.string.goals_empty_title),
                message = stringResource(R.string.goals_empty_message),
                tag = GoalsTags.EMPTY
            )
        }

        else -> GoalList(state, actions)
    }
}

// The empty and error states can be pulled too: a goal created elsewhere shows up without leaving the tab.
@Composable
private fun Pullable(state: GoalsUiState, actions: GoalsActions, content: @Composable () -> Unit) {
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = actions.onPullToRefresh,
        modifier = Modifier.fillMaxSize().testTag(GoalsTags.REFRESH)
    ) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            content()
        }
    }
}

@Composable
private fun GoalList(state: GoalsUiState, actions: GoalsActions) {
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = actions.onPullToRefresh,
        modifier = Modifier.fillMaxSize().testTag(GoalsTags.REFRESH)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.goals, key = { it.id }) { goal -> GoalCard(goal, actions) }
            state.failure?.let { failure ->
                item {
                    ErrorBanner(
                        text = stringResource(requestFailureMessage(failure)),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
            item { MissingHeader() }
            missingSection(state.missing, state.missingFailure)
        }
    }
}

@Composable
private fun GoalCard(goal: GoalSummary, actions: GoalsActions) {
    Surface(
        onClick = { actions.onEdit(goal) },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag(GoalsTags.item(goal.id))
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = goal.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = percentText(goal.progress),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag(GoalsTags.percent(goal.id))
                )
            }
            Text(
                text = subtitle(goal),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GoalProgressBar(fraction = goal.progress.fraction())
            ProgressDetails(goal)
            GoalButtons(goal, actions)
        }
    }
}

@Composable
private fun GoalButtons(goal: GoalSummary, actions: GoalsActions) {
    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
        TextButton(
            onClick = { actions.onEdit(goal) },
            modifier = Modifier.testTag(GoalsTags.edit(goal.id))
        ) {
            Text(
                text = stringResource(R.string.goals_edit),
                color = MaterialTheme.colorScheme.secondary
            )
        }
        TextButton(
            onClick = { actions.onAskDelete(goal) },
            modifier = Modifier.testTag(GoalsTags.delete(goal.id))
        ) {
            Text(
                text = stringResource(R.string.goals_delete),
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

// What the service counted: the copies (acquired, target, missing), « Objectif terminé » when every card
// is reached, and the secret cards of an extension apart, never in the percentage of the set.
@Composable
private fun ProgressDetails(goal: GoalSummary) {
    val progress = goal.progress
    val style = MaterialTheme.typography.bodySmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    if (progress.isComplete) {
        Text(
            text = stringResource(R.string.goals_complete),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.testTag(GoalsTags.complete(goal.id))
        )
    }
    if (progress.hasCopies) {
        Text(
            text = pluralStringResource(
                R.plurals.goals_copies,
                progress.target,
                progress.acquired,
                progress.target,
                progress.missing
            ),
            style = style,
            color = color,
            modifier = Modifier.testTag(GoalsTags.copies(goal.id))
        )
    }
    goal.secretProgress?.let { secret ->
        Text(
            text = pluralStringResource(
                R.plurals.goals_secret_progress,
                secret.missing,
                secret.completed,
                secret.total,
                secret.missing
            ),
            style = style,
            color = color,
            modifier = Modifier.testTag(GoalsTags.secret(goal.id))
        )
    }
}

// « Sélection personnelle · 6 cartes sur 9 » (an extension goal is named with its extension).
@Composable
private fun subtitle(goal: GoalSummary): String {
    val kind = stringResource(kindLabel(goal.kind))
    val label = if (goal.kind == GoalKind.SET && goal.setName != null) {
        stringResource(R.string.goals_kind_with_set, kind, goal.setName)
    } else {
        kind
    }
    val count = if (goal.progress.total == 0) {
        stringResource(R.string.goals_no_card)
    } else {
        pluralStringResource(
            R.plurals.goals_progress_count,
            goal.progress.completed,
            goal.progress.completed,
            goal.progress.total
        )
    }
    return "$label · $count"
}

@Composable
private fun percentText(progress: GoalProgress): String =
    progress.percent?.let { stringResource(R.string.goals_percent, it) }
        ?: stringResource(R.string.goals_percent_none)

private fun GoalProgress.fraction(): Float = if (total <= 0) 0f else completed.toFloat() / total

@Composable
private fun MissingHeader() {
    Text(
        text = stringResource(R.string.goals_missing_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .testTag(GoalsTags.MISSING)
            .semantics { heading() }
    )
}

private fun androidx.compose.foundation.lazy.LazyListScope.missingSection(
    missing: List<MissingCard>?,
    failure: RequestFailure?
) {
    when {
        failure != null -> item {
            ErrorBanner(
                text = stringResource(requestFailureMessage(failure)),
                modifier = Modifier.padding(horizontal = 16.dp).testTag(GoalsTags.MISSING_ERROR)
            )
        }

        missing == null -> item {
            LoadingLine(stringResource(R.string.goals_loading), "${GoalsTags.MISSING}_loading")
        }

        missing.isEmpty() -> item {
            Text(
                text = stringResource(R.string.goals_missing_none),
                modifier = Modifier.padding(horizontal = 16.dp).testTag(GoalsTags.MISSING_NONE)
            )
        }

        else -> items(missing, key = { "missing-${it.card.id}" }) { MissingRow(it) }
    }
}

@Composable
private fun MissingRow(card: MissingCard) {
    Column(modifier = Modifier.testTag(GoalsTags.missing(card.card.id))) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CardImage(card.card.imageUrl, card.card.name, Modifier.width(36.dp), dashed = true)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = card.card.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(
                        R.string.goals_missing_line,
                        card.card.setName ?: stringResource(R.string.card_no_set),
                        card.missing
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PriorityPill(card.priority)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    }
}

// The deletion is only asked here; the goal stays on screen until the server confirmed it.
@Composable
private fun DeleteDialog(goal: GoalSummary, state: GoalsUiState, actions: GoalsActions) {
    AlertDialog(
        onDismissRequest = actions.onCancelDelete,
        modifier = Modifier.testTag(GoalsTags.DELETE_DIALOG),
        title = { Text(stringResource(R.string.goals_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.goals_delete_message, goal.name))
                state.deleteFailure?.let {
                    Column(modifier = Modifier.testTag(GoalsTags.DELETE_ERROR)) {
                        ErrorBanner(stringResource(requestFailureMessage(it)))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = actions.onConfirmDelete,
                enabled = !state.isDeleting,
                modifier = Modifier.testTag(GoalsTags.DELETE_CONFIRM)
            ) {
                val label = if (state.isDeleting) {
                    R.string.goals_deleting
                } else {
                    R.string.goals_delete_confirm
                }
                Text(stringResource(label))
            }
        },
        dismissButton = {
            TextButton(
                onClick = actions.onCancelDelete,
                enabled = !state.isDeleting,
                modifier = Modifier.testTag(GoalsTags.DELETE_CANCEL)
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
@Suppress("MagicNumber") // The figures of the mock-up.
private fun GoalsScreenPreview() {
    PokeLedgerTheme {
        GoalsScreen(
            state = GoalsUiState(
                goals = listOf(
                    GoalSummary(
                        "1",
                        "Famille Évoli",
                        GoalKind.CUSTOM,
                        null,
                        targetCount = 9,
                        progress = GoalProgress(6, 9)
                    ),
                    GoalSummary(
                        "2",
                        "Extension 151",
                        GoalKind.SET,
                        "151",
                        targetCount = 165,
                        progress = GoalProgress(112, 165)
                    )
                ),
                isLoading = false,
                missing = emptyList()
            ),
            actions = GoalsActions()
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun GoalsScreenEmptyDarkPreview() {
    PokeLedgerTheme(darkTheme = true) {
        GoalsScreen(state = GoalsUiState(isLoading = false), actions = GoalsActions())
    }
}
