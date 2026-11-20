package ca.cstjean.pokeledger.ui.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.cardReference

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

/** Which wanted cards show their settings, and how the user unfolds or folds one. */
internal class TargetFolding(
    val isOpen: (EditorTarget) -> Boolean,
    val onToggle: (cardId: String) -> Unit
)

/**
 * The wanted cards. Secret cards (RM-GOL-09) have their own section and their own count, so they are
 * never mixed into the progress of the base set.
 */
internal fun LazyListScope.targetsSection(
    state: GoalEditorUiState,
    actions: GoalEditorActions,
    folding: TargetFolding,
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

            is TargetsItem.Row -> TargetRow(
                target = item.target,
                busy = state.isSaving,
                actions = actions,
                open = folding.isOpen(item.target),
                onToggle = { folding.onToggle(item.target.card.id) },
                focus = focusFor(item.target.card.id),
                removable =
                    state.kind != ca.cstjean.pokeledger.domain.goals.GoalKind.SET ||
                        !item.target.isSecret
            )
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

private const val HEADER_ITEMS = 1 // the hint of the « Cartes » step

// A quantity that is not a valid number counts as 1 for the display only; saving still refuses it.
private fun quantityOf(target: EditorTarget): Int = target.quantityText.trim().toIntOrNull() ?: 1

/**
 * A wanted card. Folded: its picture, its name, what identifies it, its quantity and priority, and whether it
 * is owned; pressing it unfolds its settings (quantity, priority, « Retirer »). Unfolded, « ^ » folds it again.
 */
@Composable
@Suppress("LongParameterList", "LongMethod") // One row: its card, its two states, its callbacks.
private fun TargetRow(
    target: EditorTarget,
    busy: Boolean,
    actions: GoalEditorActions,
    open: Boolean,
    onToggle: () -> Unit,
    focus: FocusRequester,
    removable: Boolean
) {
    val cardId = target.card.id
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(GoalEditorTags.target(cardId))
    ) {
        Column {
            TargetHead(target, open, onToggle)
            if (open) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                    if (removable) {
                        SecondaryPill(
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
        }
    }
}

// The head of the row, always shown: pressing it (or its arrow) unfolds or folds the settings.
@Composable
private fun TargetHead(target: EditorTarget, open: Boolean, onToggle: () -> Unit) {
    val card = target.card
    val action = stringResource(
        if (open) R.string.goal_target_fold else R.string.goal_target_unfold,
        card.name
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = action, role = Role.Button, onClick = onToggle)
            .testTag(GoalEditorTags.fold(card.id))
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)
    ) {
        CardImage(card.imageUrl, card.name, Modifier.width(THUMB_WIDTH))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = card.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = cardReference(card),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(
                    R.string.goal_target_summary,
                    target.quantityText.ifBlank { "?" },
                    stringResource(priorityLabel(target.priority))
                ),
                style = MaterialTheme.typography.bodySmall
            )
            OwnershipStatus(target)
        }
        Icon(
            painter = painterResource(
                if (open) R.drawable.ic_expand_less else R.drawable.ic_expand_more
            ),
            contentDescription = action,
            modifier = Modifier.padding(8.dp)
        )
    }
}

private val THUMB_WIDTH = 44.dp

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
