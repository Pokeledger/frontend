package ca.cstjean.pokeledger.ui.goals

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.goals.Goal
import ca.cstjean.pokeledger.domain.goals.GoalTarget
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.GoalProgressBar
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PillButton
import ca.cstjean.pokeledger.ui.common.PriorityPill
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.rememberSystemBack

/** Test tags of the page of a goal. */
object GoalDetailTags {
    const val EDIT = "goal_detail_edit"
    const val LOADING = "goal_detail_loading"
    const val ERROR = "goal_detail_error"
    const val RETRY = "goal_detail_retry"
    const val NOT_FOUND = "goal_detail_not_found"
    const val GRID = "goal_detail_grid"
    const val EMPTY = "goal_detail_empty"

    fun filter(filter: GoalCardFilter) = "goal_detail_filter_${filter.name.lowercase()}"

    fun card(cardId: String) = "goal_detail_card_$cardId"
}

/** Callbacks of [GoalDetailScreen]. */
data class GoalDetailActions(
    val onEdit: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onFilter: (GoalCardFilter) -> Unit = {},
    val onOpenCard: (CatalogCard) -> Unit = {}
)

/** The page of a goal bound to [GoalDetailViewModel]; the caller calls `open(id)` each time it shows it. */
@Composable
fun GoalDetailRoute(
    viewModel: GoalDetailViewModel,
    goalId: String,
    onEdit: () -> Unit,
    onOpenCard: (CatalogCard) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    GoalDetailScreen(
        state = if (state.goalId == goalId) state else GoalDetailUiState(goalId = goalId),
        actions = GoalDetailActions(
            onEdit = onEdit,
            onRetry = viewModel::retry,
            onFilter = viewModel::selectFilter,
            onOpenCard = onOpenCard
        )
    )
}

/**
 * The page of a goal (P2A26E1-152): its progress, then its cards, filtered (Toutes, Acquises, Manquantes,
 * Secrètes), the acquired ones in colour with a ✓, the missing ones faded. A card opens its detail; « Modifier »
 * opens the editor. Android's back returns to the goals.
 */
@Composable
fun GoalDetailScreen(
    state: GoalDetailUiState,
    actions: GoalDetailActions,
    modifier: Modifier = Modifier
) {
    val goal = state.goal
    Column(modifier = modifier.fillMaxSize()) {
        ScreenTitle(
            text = goal?.name ?: stringResource(R.string.goals_title),
            onBack = rememberSystemBack(),
            action = if (goal != null) {
                {
                    PillButton(
                        text = stringResource(R.string.goals_edit),
                        onClick = actions.onEdit,
                        tag = GoalDetailTags.EDIT
                    )
                }
            } else {
                null
            }
        )
        val failure = state.failure
        if (state.isLoading && goal != null) {
            LoadingLine(stringResource(R.string.goal_detail_loading), GoalDetailTags.LOADING)
        }
        when {
            state.notFound -> InfoPanel(
                title = stringResource(R.string.goal_detail_not_found),
                message = stringResource(R.string.goal_editor_not_found),
                tag = GoalDetailTags.NOT_FOUND
            )

            state.isLoading && goal == null ->
                LoadingLine(stringResource(R.string.goal_detail_loading), GoalDetailTags.LOADING)

            goal == null && failure != null ->
                FailureWithRetry(
                    failure,
                    actions.onRetry,
                    GoalDetailTags.ERROR,
                    GoalDetailTags.RETRY
                )

            goal != null -> GoalCards(goal, state, actions)
        }
    }
}

@Composable
private fun GoalCards(goal: Goal, state: GoalDetailUiState, actions: GoalDetailActions) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(COLUMNS),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag(GoalDetailTags.GRID)
    ) {
        item(key = "summary", span = { GridItemSpan(maxLineSpan) }) { Summary(goal) }
        if (goal.targets.isNotEmpty()) {
            item(key = "filters", span = { GridItemSpan(maxLineSpan) }) { Filters(state, actions) }
        }
        val shown = state.shown
        when {
            goal.targets.isEmpty() -> item(key = "no-card", span = { GridItemSpan(maxLineSpan) }) {
                EmptyLine(stringResource(R.string.goal_detail_no_card))
            }

            shown.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyLine(stringResource(R.string.goal_detail_empty))
            }

            else -> items(shown, key = { it.card.id }) { target ->
                GoalCardTile(target, state.photos[target.card.id]) {
                    actions.onOpenCard(target.card)
                }
            }
        }
    }
}

// « Sélection personnelle · 6 cartes sur 9 », the bar, the copies and the secret cards apart.
@Composable
private fun Summary(goal: Goal) {
    val progress = goal.progress
    Column(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val kind = stringResource(kindLabel(goal.kind))
        Text(
            text =
                goal.setName?.let {
                    stringResource(R.string.goals_kind_with_set, kind, it)
                } ?: kind,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        GoalProgressBar(fraction = progress.fraction())
        Text(
            text = if (progress.total == 0) {
                stringResource(R.string.goals_no_card)
            } else {
                pluralStringResource(
                    R.plurals.goals_progress_count,
                    progress.completed,
                    progress.completed,
                    progress.total
                ) + " · " + percentText(progress)
            },
            style = MaterialTheme.typography.bodySmall
        )
        goal.secretProgress?.let { secret ->
            Text(
                text = pluralStringResource(
                    R.plurals.goals_secret_progress,
                    secret.missing,
                    secret.completed,
                    secret.total,
                    secret.missing
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// « Toutes | Acquises | Manquantes | Secrètes », each with its count; Secrètes only when the goal has some.
@Composable
private fun Filters(state: GoalDetailUiState, actions: GoalDetailActions) {
    val total = state.goal?.targets.orEmpty().size
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    ) {
        FilterOption(GoalCardFilter.ALL, R.string.goal_detail_filter_all, total, state, actions)
        FilterOption(
            GoalCardFilter.OWNED,
            R.string.goal_detail_filter_owned,
            state.owned.size,
            state,
            actions
        )
        FilterOption(
            GoalCardFilter.MISSING,
            R.string.goal_detail_filter_missing,
            state.missing.size,
            state,
            actions
        )
        if (state.secret.isNotEmpty()) {
            FilterOption(
                GoalCardFilter.SECRET,
                R.string.goal_detail_filter_secret,
                state.secret.size,
                state,
                actions
            )
        }
    }
}

@Composable
@Suppress("LongParameterList") // One chip: its filter, its text, its count, the screen.
private fun FilterOption(
    filter: GoalCardFilter,
    label: Int,
    count: Int,
    state: GoalDetailUiState,
    actions: GoalDetailActions
) {
    ChoiceChip(
        label = stringResource(label, count),
        selected = state.filter == filter,
        enabled = true,
        tag = GoalDetailTags.filter(filter),
        onClick = { actions.onFilter(filter) }
    )
}

@Composable
private fun EmptyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            horizontal = 4.dp,
            vertical = 8.dp
        ).testTag(GoalDetailTags.EMPTY)
    )
}

@Composable
private fun GoalCardTile(target: GoalTarget, photoUrl: String?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(GoalDetailTags.card(target.card.id))
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // The priority sits on the corner of the picture: « Moyenne » is wider than « Haute », and beside the
            // count it pushed « 0 / 1 » onto two lines; every tile now has the same height.
            Box {
                GoalCardThumb(target, photoUrl, Modifier.fillMaxWidth())
                if (!target.isComplete) {
                    PriorityPill(target.priority, Modifier.align(Alignment.TopStart).padding(4.dp))
                }
            }
            Text(
                text = target.card.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(
                    R.string.goal_detail_owned_of,
                    target.acquired,
                    target.targetQuantity
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/**
 * The picture of a wanted card. Once its target is reached: the photo of the user's copy ([photoUrl], from the
 * inventory) when there is one, otherwise the catalog picture, with a ✓. While it is missing: always the catalog
 * picture, faded with a dashed frame. Shared by the strip of the goals list and the page of a goal.
 */
@Composable
internal fun GoalCardThumb(target: GoalTarget, photoUrl: String?, modifier: Modifier = Modifier) {
    val owned = stringResource(R.string.goal_detail_card_owned, target.card.name)
    Box(modifier = modifier) {
        CardImage(
            imageUrl = target.card.imageUrl,
            cardName = target.card.name,
            dashed = !target.isComplete,
            photoUrl = photoUrl.takeIf { target.isComplete },
            modifier = Modifier
                .fillMaxWidth()
                .then(if (target.isComplete) Modifier else Modifier.alpha(MISSING_ALPHA))
        )
        if (target.isComplete) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(CHECK_SIZE)
                    .semantics { contentDescription = owned }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(text = "✓", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

private const val COLUMNS = 3
private const val MISSING_ALPHA = 0.45f
private val CHECK_SIZE = 18.dp
