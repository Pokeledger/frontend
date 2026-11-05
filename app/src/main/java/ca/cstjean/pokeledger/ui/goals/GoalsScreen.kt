@file:Suppress("TooManyFunctions") // A Compose screen: one small composable per part.

package ca.cstjean.pokeledger.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalSummary
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/** Test tags of the goals list. */
object GoalsTags {
    const val CREATE = "goals_create"
    const val LOADING = "goals_loading"
    const val EMPTY = "goals_empty"
    const val ERROR = "goals_error"
    const val RETRY = "goals_retry"
    const val NOTICE = "goals_notice"
    const val DELETE_DIALOG = "goals_delete_dialog"
    const val DELETE_CONFIRM = "goals_delete_confirm"
    const val DELETE_CANCEL = "goals_delete_cancel"
    const val DELETE_ERROR = "goals_delete_error"

    fun item(id: String) = "goals_item_$id"

    fun edit(id: String) = "goals_edit_$id"

    fun delete(id: String) = "goals_delete_$id"
}

/** Callbacks of [GoalsScreen], grouped so the screen stays independent from the ViewModel. */
data class GoalsActions(
    val onCreate: () -> Unit = {},
    val onEdit: (GoalSummary) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAskDelete: (GoalSummary) -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onCancelDelete: () -> Unit = {}
)

/**
 * The goals list bound to [GoalsViewModel]. It reads the list again each time it is shown, so a change
 * is only visible once the server has it. [saved] is true when the editor just closed after a save the
 * server confirmed.
 */
@Composable
fun GoalsRoute(
    saved: Boolean,
    onCreate: () -> Unit,
    onEdit: (GoalSummary) -> Unit,
    viewModel: GoalsViewModel = hiltViewModel()
) {
    LaunchedEffect(Unit) { viewModel.open(saved) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    GoalsScreen(
        state = state,
        actions = GoalsActions(
            onCreate = onCreate,
            onEdit = onEdit,
            onRetry = viewModel::refresh,
            onAskDelete = viewModel::askDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onCancelDelete = viewModel::cancelDelete
        )
    )
}

@Composable
fun GoalsScreen(state: GoalsUiState, actions: GoalsActions, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.goals_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Button(
                onClick = actions.onCreate,
                modifier = Modifier.fillMaxWidth().testTag(GoalsTags.CREATE)
            ) {
                Text(stringResource(R.string.goals_create))
            }
            state.notice?.let { Notice(it) }
            GoalsContent(state, actions)
        }
        state.pendingDelete?.let { DeleteDialog(it, state, actions) }
    }
}

// Shown only after the server confirmed the change.
@Composable
private fun Notice(notice: GoalsNotice) {
    val text = when (notice) {
        GoalsNotice.SAVED -> R.string.goals_notice_saved
        GoalsNotice.DELETED -> R.string.goals_notice_deleted
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(GoalsTags.NOTICE)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Text(text = stringResource(text), modifier = Modifier.padding(12.dp))
    }
}

@Composable
private fun GoalsContent(state: GoalsUiState, actions: GoalsActions) {
    val failure = state.failure
    when {
        state.isLoading -> LoadingMessage()
        state.goals.isEmpty() && failure != null -> LoadFailure(failure, actions.onRetry)
        state.goals.isEmpty() -> EmptyGoals()
        else -> GoalList(state, actions)
    }
}

@Composable
private fun LoadingMessage() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .testTag(GoalsTags.LOADING)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
        Text(stringResource(R.string.goals_loading))
    }
}

@Composable
private fun LoadFailure(failure: RequestFailure, onRetry: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag(GoalsTags.ERROR)
    ) {
        ErrorBanner(stringResource(requestFailureMessage(failure)))
        OutlinedButton(onClick = onRetry, modifier = Modifier.testTag(GoalsTags.RETRY)) {
            Text(stringResource(R.string.action_retry))
        }
    }
}

@Composable
private fun EmptyGoals() {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(GoalsTags.EMPTY)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.goals_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.goals_empty_message),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun GoalList(state: GoalsUiState, actions: GoalsActions) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.goals, key = { it.id }) { goal -> GoalRow(goal, actions) }
        state.failure?.let { failure ->
            item { ErrorBanner(stringResource(requestFailureMessage(failure))) }
        }
    }
}

@Composable
private fun GoalRow(goal: GoalSummary, actions: GoalsActions) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(GoalsTags.item(goal.id))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = goal.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(kindLabel(goal.kind)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            goal.setName?.let {
                Text(text = stringResource(R.string.goals_set_line, it))
            }
            Text(text = stringResource(R.string.goals_target_count, goal.targetCount))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
private fun GoalsScreenPreview() {
    PokeLedgerTheme {
        GoalsScreen(
            state = GoalsUiState(
                goals = listOf(
                    GoalSummary("1", "Ma wishlist", GoalKind.WISHLIST, null, targetCount = 3),
                    GoalSummary("2", "Compléter 151", GoalKind.SET, "151", targetCount = 9)
                ),
                isLoading = false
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
