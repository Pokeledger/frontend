package ca.cstjean.pokeledger.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardSummary
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/** One item of the targets section of the form, in the order they are shown. */
private sealed interface TargetsItem {
    val key: Any

    data object Title : TargetsItem {
        override val key: Any = "title"
    }

    data object Empty : TargetsItem {
        override val key: Any = "empty"
    }

    data class Progress(val targets: List<EditorTarget>, val tag: String) : TargetsItem {
        override val key: Any = "progress-$tag"
    }

    data object SecretTitle : TargetsItem {
        override val key: Any = "secret-title"
    }

    data class Row(val target: EditorTarget) : TargetsItem {
        override val key: Any = target.card.id
    }
}

// The count is shown only when the server has read every card, never a guess for a new one.
private fun group(targets: List<EditorTarget>, progressTag: String): List<TargetsItem> = buildList {
    if (targets.isNotEmpty() && targets.all { it.owned != null }) {
        add(TargetsItem.Progress(targets, progressTag))
    }
    targets.forEach { add(TargetsItem.Row(it)) }
}

private fun targetsItems(state: GoalEditorUiState): List<TargetsItem> = buildList {
    add(TargetsItem.Title)
    if (state.targets.isEmpty()) add(TargetsItem.Empty)
    addAll(group(state.baseTargets, GoalEditorTags.BASE_PROGRESS))
    if (state.secretTargets.isNotEmpty()) {
        add(TargetsItem.SecretTitle)
        addAll(group(state.secretTargets, GoalEditorTags.SECRET_PROGRESS))
    }
}

/**
 * The wanted cards. Secret cards (RM-GOL-09) have their own section and their own count, so they are
 * never mixed into the progress of the base set.
 */
internal fun LazyListScope.targetsSection(
    state: GoalEditorUiState,
    actions: GoalEditorActions,
    focusFor: (String) -> FocusRequester
) {
    items(targetsItems(state), key = { it.key }) { item ->
        when (item) {
            TargetsItem.Title -> Text(
                text = stringResource(R.string.goal_targets_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            TargetsItem.Empty -> Text(
                text = stringResource(R.string.goal_targets_empty),
                modifier = Modifier.testTag(GoalEditorTags.TARGETS_EMPTY)
            )

            is TargetsItem.Progress -> {
                val acquired = item.targets.count { (it.owned ?: 0) >= quantityOf(it) }
                Text(
                    text = stringResource(
                        R.string.goal_targets_progress,
                        acquired,
                        item.targets.size
                    ),
                    modifier = Modifier.testTag(item.tag)
                )
            }

            TargetsItem.SecretTitle -> Column(
                modifier = Modifier.testTag(GoalEditorTags.SECRET_SECTION)
            ) {
                Text(
                    text = stringResource(R.string.goal_targets_secret_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.goal_targets_secret_note),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            is TargetsItem.Row ->
                TargetRow(item.target, state.isSaving, actions, focusFor(item.target.card.id))
        }
    }
}

/**
 * The position, in the list of the form (its header, then [targetsSection]), of the row of the card
 * [cardId]: where to scroll to reach its quantity field. It reads the same list the section draws.
 */
internal fun targetItemIndex(state: GoalEditorUiState, cardId: String): Int {
    val position = targetsItems(state).indexOfFirst { it is TargetsItem.Row && it.key == cardId }
    return HEADER_ITEMS + position.coerceAtLeast(0)
}

private const val HEADER_ITEMS = 1 // the header: name, kind, extension

// A quantity that is not a valid number counts as 1 for the display only; saving still refuses it.
private fun quantityOf(target: EditorTarget): Int = target.quantityText.trim().toIntOrNull() ?: 1

@Composable
private fun TargetRow(
    target: EditorTarget,
    busy: Boolean,
    actions: GoalEditorActions,
    focus: FocusRequester
) {
    val cardId = target.card.id
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(GoalEditorTags.target(cardId))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CardSummary(target.card)
            OwnershipStatus(target)
            CardTextField(
                value = target.quantityText,
                onValueChange = { actions.onQuantityChange(cardId, it) },
                label = stringResource(R.string.goal_target_quantity_label),
                tag = GoalEditorTags.quantity(cardId),
                modifier = Modifier.focusRequester(focus),
                error = target.error?.let { stringResource(targetErrorMessage(it)) },
                enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Text(
                text = stringResource(R.string.goal_target_priority_label),
                style = MaterialTheme.typography.titleSmall
            )
            PriorityChoice(
                selected = target.priority,
                enabled = !busy,
                tag = { GoalEditorTags.priority(cardId, it) },
                onSelect = { actions.onPriorityChange(cardId, it) }
            )
            TextButton(
                onClick = { actions.onRemove(cardId) },
                enabled = !busy,
                modifier = Modifier.testTag(GoalEditorTags.remove(cardId))
            ) {
                Text(
                    text = stringResource(R.string.goal_target_remove),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

// A wanted card that is not owned is named as such; wanting it never adds it to the inventory.
@Composable
private fun OwnershipStatus(target: EditorTarget) {
    val owned = target.owned
    val text = when {
        owned == null -> stringResource(R.string.goal_target_status_after_save)
        owned == 0 -> stringResource(R.string.goal_target_not_owned)
        else -> stringResource(R.string.goal_target_owned, owned)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = if (owned == 0) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.testTag(GoalEditorTags.status(target.card.id))
    )
}

/** Looking cards up in the catalog to add them to the goal. */
internal fun LazyListScope.searchSection(state: GoalEditorUiState, actions: GoalEditorActions) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.goal_search_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            CardTextField(
                value = state.query,
                onValueChange = actions.onQueryChange,
                label = stringResource(R.string.goal_search_label),
                tag = GoalEditorTags.QUERY,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onDone = actions.onSearch
            )
            BusyButton(
                text = stringResource(R.string.goal_search_action),
                busyText = stringResource(R.string.goal_search_loading),
                busy = state.isSearching,
                onClick = actions.onSearch,
                modifier = Modifier.testTag(GoalEditorTags.SEARCH)
            )
            state.duplicate?.let { card ->
                Column(modifier = Modifier.testTag(GoalEditorTags.DUPLICATE)) {
                    ErrorBanner(stringResource(R.string.goal_search_duplicate, card.name))
                }
            }
            SearchStatus(state, actions)
        }
    }
    items(state.results, key = { "result-${it.id}" }) { card ->
        val added = state.targets.any { it.card.id == card.id }
        ResultRow(card, added, onAdd = { actions.onAddCard(card) })
    }
    if (state.hasMore) {
        item {
            BusyButton(
                text = stringResource(R.string.goal_search_more),
                busyText = stringResource(R.string.goal_search_loading),
                busy = state.isLoadingMore,
                onClick = actions.onLoadMore,
                modifier = Modifier.testTag(GoalEditorTags.MORE)
            )
        }
    }
}

@Composable
private fun SearchStatus(state: GoalEditorUiState, actions: GoalEditorActions) {
    val failure = state.searchFailure
    when {
        failure != null -> Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.testTag(GoalEditorTags.SEARCH_ERROR)
        ) {
            ErrorBanner(stringResource(requestFailureMessage(failure)))
            OutlinedButton(
                onClick = actions.onSearch,
                modifier = Modifier.testTag(GoalEditorTags.SEARCH_RETRY)
            ) {
                Text(stringResource(R.string.action_retry))
            }
        }

        state.searched && !state.isSearching && state.results.isEmpty() -> Text(
            text = stringResource(R.string.goal_search_empty),
            modifier = Modifier
                .testTag(GoalEditorTags.SEARCH_EMPTY)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

@Composable
private fun ResultRow(card: CatalogCard, added: Boolean, onAdd: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(GoalEditorTags.result(card.id))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CardSummary(card, modifier = Modifier.weight(1f))
            val label = stringResource(R.string.goal_search_add, card.name)
            if (added) {
                Text(
                    text = stringResource(R.string.goal_search_in_goal),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            // A card already in the goal can still be tapped: the screen then names the duplicate.
            Button(
                onClick = onAdd,
                modifier = Modifier
                    .testTag(GoalEditorTags.add(card.id))
                    .semantics { contentDescription = label }
            ) {
                Text(stringResource(R.string.goal_add_short))
            }
        }
    }
}
