@file:Suppress("TooManyFunctions") // A Compose screen: one small composable per part.

package ca.cstjean.pokeledger.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.goals.Goal
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import ca.cstjean.pokeledger.domain.goals.GoalSummary
import ca.cstjean.pokeledger.domain.goals.GoalTarget
import ca.cstjean.pokeledger.ui.common.BusyLabel
import ca.cstjean.pokeledger.ui.common.DangerPill
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PillButton
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import kotlinx.coroutines.delay

object GoalsTags {
    const val CREATE = "goals_create"
    const val LOADING = "goals_loading"
    const val EMPTY = "goals_empty"
    const val ERROR = "goals_error"
    const val RETRY = "goals_retry"
    const val NOTICE = "goals_notice"
    const val REFRESH = "goals_refresh"
    const val DELETE_DIALOG = "goals_delete_dialog"
    const val DELETE_CONFIRM = "goals_delete_confirm"
    const val DELETE_CANCEL = "goals_delete_cancel"
    const val DELETE_ERROR = "goals_delete_error"

    fun item(id: String) = "goals_item_$id"

    fun percent(id: String) = "goals_percent_$id"

    fun menu(id: String) = "goals_menu_$id"

    fun edit(id: String) = "goals_edit_$id"

    fun delete(id: String) = "goals_delete_$id"

    fun complete(id: String) = "goals_complete_$id"

    fun copies(id: String) = "goals_copies_$id"

    fun secret(id: String) = "goals_secret_$id"

    /** The chips « Manquantes n » and « Acquises n » of the strip of a goal. */
    fun showMissing(id: String) = "goals_show_missing_$id"

    fun showOwned(id: String) = "goals_show_owned_$id"

    /** A card of the strip of goal [id]. */
    fun stripCard(id: String, cardId: String) = "goals_strip_${id}_$cardId"
}

data class GoalsActions(
    val onCreate: () -> Unit = {},
    /** Opens the page of a goal: its cards, filtered, then « Modifier ». */
    val onOpen: (GoalSummary) -> Unit = {},
    val onEdit: (GoalSummary) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onPullToRefresh: () -> Unit = {},
    val onAskDelete: (GoalSummary) -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onCancelDelete: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
    val onRetryDetail: (String) -> Unit = {}
)

/**
 * The goals list bound to [GoalsViewModel]. The caller reads it again each time it is shown, so a change,
 * and the progress after a card was added, are visible once the server has them.
 */
@Composable
fun GoalsRoute(
    viewModel: GoalsViewModel,
    onCreate: () -> Unit,
    onOpen: (GoalSummary) -> Unit,
    onEdit: (GoalSummary) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    GoalsScreen(
        state = state,
        actions = GoalsActions(
            onCreate = onCreate,
            onOpen = onOpen,
            onEdit = onEdit,
            onRetry = viewModel::refresh,
            onPullToRefresh = viewModel::pullToRefresh,
            onAskDelete = viewModel::askDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onCancelDelete = viewModel::cancelDelete,
            onDismissNotice = viewModel::dismissNotice,
            onRetryDetail = viewModel::retryDetail
        )
    )
}

/**
 * « Objectifs » (mock-up B): a card per goal with its ring of progress, then a strip of its cards,
 * the missing ones or the acquired ones. Pressing a goal opens its page.
 */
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
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.goals, key = { it.id }) { goal ->
                GoalCard(goal, state, actions)
            }
            state.failure?.let { failure ->
                item {
                    ErrorBanner(
                        text = stringResource(requestFailureMessage(failure)),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalCard(goal: GoalSummary, state: GoalsUiState, actions: GoalsActions) {
    Surface(
        onClick = { actions.onOpen(goal) },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag(GoalsTags.item(goal.id))
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(goal)
                Column(
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = goal.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle(goal),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GoalMenu(goal, actions)
            }
            Column(modifier = Modifier.padding(end = 16.dp)) { ProgressDetails(goal) }
            GoalDetailStatus(goal.id, state, actions)
            state.details[goal.id]?.let { GoalStrip(goal.id, it, state.photos) }
        }
    }
}

@Composable
private fun GoalDetailStatus(id: String, state: GoalsUiState, actions: GoalsActions) {
    Column(Modifier.padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.detailFailures[id]?.let { failure ->
            Text(
                stringResource(
                    if (id in
                        state.details
                    ) {
                        R.string.goals_detail_stale
                    } else {
                        R.string.goals_detail_unavailable
                    }
                ),
                modifier = Modifier.testTag("goals_detail_warning_$id")
            )
            if (id !in state.loadingDetails && !state.isRefreshing) {
                FailureWithRetry(
                    failure,
                    { actions.onRetryDetail(id) },
                    "goals_detail_error_$id",
                    "goals_detail_retry_$id"
                )
            }
        }
        if (id in state.loadingDetails) {
            LoadingLine(stringResource(R.string.goals_loading), "goals_detail_loading_$id")
        }
    }
}

// The ring of the progress (the cards that reached their target), its percentage in the middle.
@Composable
private fun ProgressRing(goal: GoalSummary) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(RING_SIZE)) {
        CircularProgressIndicator(
            progress = { goal.progress.fraction() },
            color = MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeWidth = 5.dp,
            modifier = Modifier.size(RING_SIZE)
        )
        Text(
            text = percentText(goal.progress),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag(GoalsTags.percent(goal.id))
        )
    }
}

// « ⋮ »: Modifier and Supprimer, out of the way of the opening of the goal.
@Composable
private fun GoalMenu(goal: GoalSummary, actions: GoalsActions) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = {
            open = true
        }, modifier = Modifier.testTag(GoalsTags.menu(goal.id))) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.goals_menu, goal.name)
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.goals_edit)) },
                onClick = {
                    open = false
                    actions.onEdit(goal)
                },
                modifier = Modifier.testTag(GoalsTags.edit(goal.id))
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.goals_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    open = false
                    actions.onAskDelete(goal)
                },
                modifier = Modifier.testTag(GoalsTags.delete(goal.id))
            )
        }
    }
}

/**
 * « Manquantes n | Acquises n », then the cards of that side in a row that slides. The missing ones come first
 * when there are some, highest priority first; an acquired card carries a ✓.
 */
@Composable
private fun GoalStrip(goalId: String, goal: Goal, photos: Map<String, String>) {
    val separate = goal.kind == GoalKind.SET
    TargetStrip(goalId, if (separate) goal.baseTargets else goal.targets, photos)
    if (separate && goal.secretTargets.isNotEmpty()) {
        Text(stringResource(R.string.goal_targets_secret_title), fontWeight = FontWeight.Bold)
        Text(
            stringResource(R.string.goal_targets_secret_note),
            style = MaterialTheme.typography.bodySmall
        )
        TargetStrip("$goalId-secrets", goal.secretTargets, photos)
    }
}

@Composable
private fun TargetStrip(goalId: String, targets: List<GoalTarget>, photos: Map<String, String>) {
    val missing = targets.filterNot { it.isComplete }.sortedBy { it.priority.ordinal }
    val owned = targets.filter { it.isComplete }
    if (targets.isEmpty()) return
    var showOwned by rememberSaveable(goalId) { mutableStateOf(missing.isEmpty()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip(
                label = stringResource(R.string.goals_strip_missing, missing.size),
                selected = !showOwned,
                enabled = true,
                tag = GoalsTags.showMissing(goalId),
                onClick = { showOwned = false }
            )
            ChoiceChip(
                label = stringResource(R.string.goals_strip_owned, owned.size),
                selected = showOwned,
                enabled = true,
                tag = GoalsTags.showOwned(goalId),
                onClick = { showOwned = true }
            )
        }
        val shown = if (showOwned) owned else missing
        if (shown.isEmpty()) {
            Text(
                text = stringResource(
                    if (showOwned) {
                        R.string.goals_strip_none_owned
                    } else {
                        R.string.goals_strip_none_missing
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(end = 16.dp)
            ) {
                items(shown, key = { it.card.id }) { target ->
                    GoalCardThumb(
                        target = target,
                        photoUrl = photos[target.card.id],
                        modifier = Modifier
                            .width(STRIP_CARD_WIDTH)
                            // Its own node: a screen reader reads each card, the picture and « acquise ».
                            .semantics(mergeDescendants = true) {}
                            .testTag(GoalsTags.stripCard(goalId, target.card.id))
                    )
                }
            }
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
internal fun subtitle(goal: GoalSummary): String {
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
internal fun percentText(progress: GoalProgress): String =
    progress.percent?.let { stringResource(R.string.goals_percent, it) }
        ?: stringResource(R.string.goals_percent_none)

internal fun GoalProgress.fraction(): Float = if (total <= 0) 0f else completed.toFloat() / total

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
            DangerPill(
                onClick = actions.onConfirmDelete,
                enabled = !state.isDeleting,
                modifier = Modifier.testTag(GoalsTags.DELETE_CONFIRM)
            ) {
                val label = if (state.isDeleting) {
                    R.string.goals_deleting
                } else {
                    R.string.goals_delete_confirm
                }
                BusyLabel(stringResource(label), busy = state.isDeleting)
            }
        },
        dismissButton = {
            SecondaryPill(
                onClick = actions.onCancelDelete,
                enabled = !state.isDeleting,
                modifier = Modifier.testTag(GoalsTags.DELETE_CANCEL)
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

private val RING_SIZE = 56.dp
private val STRIP_CARD_WIDTH = 52.dp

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
