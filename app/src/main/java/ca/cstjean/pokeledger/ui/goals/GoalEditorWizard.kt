package ca.cstjean.pokeledger.ui.goals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.PrimaryPill

/**
 * The editor in three steps: the type of goal, its name (and extension), then its cards. A goal being edited
 * keeps its type: it starts at « Nom ». A step already seen is reached again by its circle, or by Android's
 * back; « Suivant » checks the step before going on, « Enregistrer » stays at the bottom of the cards.
 */
@Composable
internal fun ColumnScope.GoalWizard(
    state: GoalEditorUiState,
    actions: GoalEditorActions,
    /** Kept by the screen: it outlives the catalogue opened by « Ajouter des cartes ». */
    memory: WizardMemory,
    onAddCards: () -> Unit = {}
) {
    val onStep = { next: GoalEditorStep -> memory.step = next }
    // A save refused since the editor last dealt with one: shown once, not again on coming back to a step.
    val freshRefusal = state.refusedSaves > memory.handledRefusals
    val steps = if (state.isEditing) {
        listOf(GoalEditorStep.DETAILS, GoalEditorStep.CARDS)
    } else {
        GoalEditorStep.entries
    }
    val step = memory.step?.takeIf { it in steps } ?: steps.first()
    val index = steps.indexOf(step)
    // Back undoes a step before it leaves the editor.
    BackHandler(enabled = index > 0 && !state.isSaving) { onStep(steps[index - 1]) }
    // A save refused because of the name or the extension returns to their step.
    LaunchedEffect(state.refusedSaves) {
        if (freshRefusal && (state.nameError != null || state.setError != null)) {
            onStep(GoalEditorStep.DETAILS)
        }
        memory.handledRefusals = state.refusedSaves
    }
    StepIndicator(steps, step, onSelect = { if (steps.indexOf(it) < index) onStep(it) })
    Box(modifier = Modifier.weight(1f)) {
        when (step) {
            GoalEditorStep.KIND -> KindStep(state, actions)
            GoalEditorStep.DETAILS -> DetailsStep(state, actions)
            GoalEditorStep.CARDS -> CardsStep(state, actions, memory, freshRefusal, onAddCards)
        }
    }
    if (step == GoalEditorStep.CARDS) {
        SaveSection(state, actions)
    } else {
        PrimaryPill(
            onClick = {
                if (step != GoalEditorStep.DETAILS ||
                    actions.onCheckDetails()
                ) {
                    onStep(steps[index + 1])
                }
            },
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth().testTag(GoalEditorTags.NEXT)
        ) {
            Text(stringResource(R.string.goal_next))
        }
    }
}

// « ① Type ② Nom ③ Cartes »: the steps done and the current one are filled; a step done is pressed to go back.
@Composable
private fun StepIndicator(
    steps: List<GoalEditorStep>,
    current: GoalEditorStep,
    onSelect: (GoalEditorStep) -> Unit
) {
    val currentIndex = steps.indexOf(current)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        steps.forEachIndexed { index, step ->
            val reached = index <= currentIndex
            val label =
                stringResource(R.string.goal_step_label, index + 1, stringResource(step.label))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .selectable(
                        selected = step == current,
                        enabled = index < currentIndex,
                        role = Role.Tab,
                        onClick = { onSelect(step) }
                    )
                    .padding(vertical = 6.dp)
                    .testTag(GoalEditorTags.step(step))
                    .semantics { contentDescription = label }
            ) {
                StepCircle(number = index + 1, reached = reached)
                Text(
                    text = stringResource(step.label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (step == current) FontWeight.Bold else FontWeight.Normal
                )
            }
            if (index < steps.lastIndex) {
                Text(text = "—", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// The number of a step in its circle: filled once reached, outlined before.
@Composable
private fun StepCircle(number: Int, reached: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (reached) colors.primary else colors.surface,
        contentColor = if (reached) colors.onPrimary else colors.onSurface,
        border = if (reached) null else BorderStroke(1.dp, colors.outline),
        modifier = Modifier.size(STEP_SIZE)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = "$number", style = MaterialTheme.typography.labelMedium)
        }
    }
}

// Step 1: three large choices, each with what it means.
@Composable
private fun KindStep(state: GoalEditorUiState, actions: GoalEditorActions) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()).selectableGroup()
    ) {
        GoalKind.entries.forEach { kind ->
            KindCard(
                kind = kind,
                selected = kind == state.kind,
                enabled = !state.isSaving,
                onClick = { actions.onSelectKind(kind) }
            )
        }
    }
}

@Composable
private fun KindCard(kind: GoalKind, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics { this.selected = selected }
            .testTag(GoalEditorTags.kind(kind))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(kindLabel(kind)),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(kindDescription(kind)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun kindDescription(kind: GoalKind): Int = when (kind) {
    GoalKind.WISHLIST -> R.string.goal_kind_wishlist_description
    GoalKind.SET -> R.string.goal_kind_set_description
    GoalKind.CUSTOM -> R.string.goal_kind_custom_description
}

// Step 2: the name; for an extension goal, the extension and the priority of its base cards.
@Composable
private fun DetailsStep(state: GoalEditorUiState, actions: GoalEditorActions) {
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(state.refusedSaves, state.nameError) {
        if (state.nameError != null) runCatching { nameFocus.requestFocus() }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        CardTextField(
            value = state.name,
            onValueChange = actions.onNameChange,
            label = stringResource(R.string.goal_name_label),
            tag = GoalEditorTags.NAME,
            modifier = Modifier.focusRequester(nameFocus),
            error = state.nameError?.let { stringResource(nameErrorMessage(it)) },
            enabled = !state.isSaving
        )
        if (state.isEditing) {
            Text(text = stringResource(kindLabel(state.kind)), fontWeight = FontWeight.Bold)
            state.setName?.let { Text(stringResource(R.string.goals_set_line, it)) }
        } else if (state.kind == GoalKind.SET) {
            SetChoice(state, actions)
        }
    }
}

// Step 3: « + Ajouter des cartes » (the catalogue), then the wanted cards, folded: a card unfolds to change its
// quantity, its priority, or to take it out. A field refused at saving is unfolded and scrolled to.
@Composable
private fun CardsStep(
    state: GoalEditorUiState,
    actions: GoalEditorActions,
    memory: WizardMemory,
    freshRefusal: Boolean,
    onAddCards: () -> Unit
) {
    val listState = rememberLazyListState()
    val quantityFocus = remember { mutableMapOf<String, FocusRequester>() }
    LaunchedEffect(state.refusedSaves) {
        if (!freshRefusal) return@LaunchedEffect
        val badTarget = state.targets.firstOrNull { it.error != null } ?: return@LaunchedEffect
        listState.scrollToItem(targetItemIndex(state, badTarget.card.id))
        withFrameNanos { }
        runCatching { quantityFocus[badTarget.card.id]?.requestFocus() }
    }
    LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryPill(
                    onClick = onAddCards,
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth().testTag(GoalEditorTags.ADD_CARDS)
                ) {
                    Text(stringResource(R.string.goal_add_cards))
                }
                // A card already in the goal is refused and named (RM-GOL-08).
                state.duplicate?.let { card ->
                    ErrorBanner(
                        text = stringResource(R.string.goal_duplicate, card.name),
                        modifier = Modifier.testTag(GoalEditorTags.DUPLICATE)
                    )
                }
                Text(
                    text = stringResource(
                        if (state.kind == GoalKind.SET) {
                            R.string.goal_cards_set_hint
                        } else {
                            R.string.goal_cards_hint
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        targetsSection(
            state = state,
            actions = actions,
            folding = TargetFolding(
                // A card refused at saving stays open: its error and its field are in view.
                isOpen = { target -> target.card.id in memory.unfolded || target.error != null },
                onToggle = memory::toggle
            ),
            focusFor = { cardId -> quantityFocus.getOrPut(cardId) { FocusRequester() } }
        )
    }
}

private val STEP_SIZE = 24.dp

/**
 * What the editor keeps while « Ajouter des cartes » covers it, and across a rotation (P2A26E1-152): the step,
 * the cards unfolded, and the last refused save already dealt with (so coming back to a step does not replay it).
 */
@Stable
internal class WizardMemory(step: GoalEditorStep?, unfolded: List<String>, handledRefusals: Int) {
    var step by mutableStateOf(step)
    var unfolded by mutableStateOf(unfolded)
        private set
    var handledRefusals by mutableIntStateOf(handledRefusals)

    fun toggle(cardId: String) {
        unfolded = if (cardId in unfolded) unfolded - cardId else unfolded + cardId
    }

    companion object {
        val Saver: Saver<WizardMemory, Any> = listSaver(
            save = { listOf(it.step?.name, ArrayList(it.unfolded), it.handledRefusals) },
            restore = { saved ->
                @Suppress("UNCHECKED_CAST")
                WizardMemory(
                    step = (saved[0] as String?)?.let(GoalEditorStep::valueOf),
                    unfolded = saved[1] as List<String>,
                    handledRefusals = saved[2] as Int
                )
            }
        )
    }
}

/** The memory of the editor, kept by its screen; [startAt] is the step it opens on (null for the first). */
@Composable
internal fun rememberWizardMemory(startAt: GoalEditorStep?, refusedSaves: Int): WizardMemory =
    rememberSaveable(saver = WizardMemory.Saver) {
        WizardMemory(startAt, emptyList(), refusedSaves)
    }
