@file:Suppress("TooManyFunctions") // A Compose screen: one small composable per part.

package ca.cstjean.pokeledger.ui.goals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.Priority
import ca.cstjean.pokeledger.ui.catalogue.CatalogueRoute
import ca.cstjean.pokeledger.ui.catalogue.CatalogueViewModel
import ca.cstjean.pokeledger.ui.common.BackPill
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.DangerPill
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

object GoalEditorTags {
    const val BACK = "goal_back"
    const val LEAVE_DIALOG = "goal_leave_dialog"
    const val LEAVE_DISCARD = "goal_leave_discard"
    const val LEAVE_KEEP = "goal_leave_keep"
    const val SET_SEARCH = "goal_set_search"
    const val LOADING = "goal_loading"
    const val NOT_FOUND = "goal_not_found"
    const val LOAD_ERROR = "goal_load_error"
    const val RETRY = "goal_retry"
    const val NAME = "goal_name"
    const val SET_LOADING = "goal_set_loading"
    const val SET_ERROR = "goal_set_error"
    const val SET_RETRY = "goal_set_retry"
    const val SET_HINT = "goal_set_hint"
    const val TARGETS_EMPTY = "goal_targets_empty"
    const val SECRET_SECTION = "goal_secret_section"
    const val BASE_PROGRESS = "goal_base_progress"
    const val SECRET_PROGRESS = "goal_secret_progress"
    const val DUPLICATE = "goal_duplicate"
    const val SAVE = "goal_save"
    const val SAVE_ERROR = "goal_save_error"
    const val NEXT = "goal_next"
    const val ADD_CARDS = "goal_add_cards"
    const val PICKER = "goal_picker"
    const val PICKER_ADDED = "goal_picker_added"
    const val PICKER_DONE = "goal_picker_done"
    const val SHEET = "goal_sheet"
    const val SHEET_ADD = "goal_sheet_add"
    const val SHEET_IN_GOAL = "goal_sheet_in_goal"

    /** The circle of a step of the editor (0 = Type, 1 = Nom, 2 = Cartes). */
    fun step(step: GoalEditorStep) = "goal_step_${step.name.lowercase()}"

    fun kind(kind: GoalKind) = "goal_kind_${kind.apiValue}"

    fun set(id: String) = "goal_set_$id"

    fun defaultPriority(priority: Priority) = "goal_default_priority_${priority.apiValue}"

    fun target(cardId: String) = "goal_target_$cardId"

    fun status(cardId: String) = "goal_status_$cardId"

    fun quantity(cardId: String) = "goal_quantity_$cardId"

    fun priority(cardId: String, priority: Priority) =
        "goal_priority_${cardId}_${priority.apiValue}"

    fun remove(cardId: String) = "goal_remove_$cardId"

    /** The head of the row of a wanted card: it unfolds and folds its settings. */
    fun fold(cardId: String) = "goal_fold_$cardId"
}

data class GoalEditorActions(
    val onBack: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onSelectKind: (GoalKind) -> Unit = {},
    val onSelectSet: (String) -> Unit = {},
    val onRetrySets: () -> Unit = {},
    val onSelectDefaultPriority: (Priority) -> Unit = {},
    val onAddCard: (CatalogCard) -> Unit = {},
    val onQuantityChange: (String, String) -> Unit = { _, _ -> },
    val onPriorityChange: (String, Priority) -> Unit = { _, _ -> },
    val onRemove: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    /** « Continuer » when leaving with changes not saved: the form stays. */
    val onKeepEditing: () -> Unit = {},
    /** « Abandonner » when leaving with changes not saved: the form closes without saving. */
    val onDiscard: () -> Unit = {},
    /** « Suivant » of the « Nom » step: checks the name and the extension, true when they are valid. */
    val onCheckDetails: () -> Boolean = { true }
)

/**
 * The goal form bound to [GoalEditorViewModel]. [editorKey] gives each visit its own ViewModel, so a new
 * visit starts empty. [goalId] is the goal to edit, or null to create one. [onClose] leaves without
 * saving; [onSaved] is called once the server confirmed the save.
 */
@Composable
fun GoalEditorRoute(
    editorKey: Int,
    goalId: String?,
    onClose: () -> Unit,
    onSaved: () -> Unit,
    viewModel: GoalEditorViewModel = hiltViewModel(key = "goal-editor-$editorKey")
) {
    LaunchedEffect(Unit) { viewModel.start(goalId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onSaved() }
    // Changes not saved are never dropped silently: leaving then asks first.
    val leave = { if (viewModel.requestClose()) onClose() }
    BackHandler(enabled = !state.isSaving, onBack = leave)
    GoalEditorScreen(
        state = state,
        catalogue = { goal ->
            // Its own catalogue: its search and filters never touch those of the Catalogue tab. One for the
            // whole app (the catalogue is the same for every account), not one per visit of the editor: it is
            // set back to the extensions each time it opens, and keeps its search across a rotation.
            val goalCatalogue = hiltViewModel<CatalogueViewModel>(key = GOAL_CATALOGUE_KEY)
            var opened by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                if (!opened) goalCatalogue.reset()
                opened = true
            }
            CatalogueRoute(
                viewModel = goalCatalogue,
                onOpenCard = goal.onOpenCard,
                title = stringResource(R.string.goal_picker_title),
                titleAction = goal.done,
                cardBadge = goal.cardBadge
            )
        },
        actions = GoalEditorActions(
            onBack = leave,
            onKeepEditing = viewModel::keepEditing,
            onDiscard = {
                viewModel.discardChanges()
                onClose()
            },
            onRetryLoad = viewModel::retryLoad,
            onNameChange = viewModel::onNameChange,
            onSelectKind = viewModel::selectKind,
            onSelectSet = viewModel::selectSet,
            onRetrySets = viewModel::retrySets,
            onSelectDefaultPriority = viewModel::selectDefaultPriority,
            onAddCard = viewModel::addCard,
            onQuantityChange = viewModel::onQuantityChange,
            onPriorityChange = viewModel::onPriorityChange,
            onRemove = viewModel::removeTarget,
            onSave = viewModel::save,
            onCheckDetails = viewModel::checkDetails
        )
    )
}

@Composable
fun GoalEditorScreen(
    state: GoalEditorUiState,
    actions: GoalEditorActions,
    modifier: Modifier = Modifier,
    /** The step shown first; null for the first step of the goal (Type, or Nom for a goal being edited). */
    startAt: GoalEditorStep? = null,
    /** The catalogue in which cards are added (« Ajouter des cartes »), drawn with what [GoalCatalogue] gives. */
    catalogue: @Composable (GoalCatalogue) -> Unit = {}
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    // Kept here, not in the wizard: it outlives the catalogue opened by « Ajouter des cartes ».
    val memory = rememberWizardMemory(startAt, state.refusedSaves)
    if (state.askLeave) LeaveDialog(actions)
    if (picking) {
        GoalCardPicker(state, actions, catalogue, onClose = {
            picking = false
        }, modifier = modifier)
        return
    }
    val title = if (state.isEditing) {
        R.string.goal_editor_edit_title
    } else {
        R.string.goal_editor_create_title
    }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // « ‹ » does what Android's back does: back a step, then leaves.
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                BackPill(
                    actions.onBack,
                    Modifier.padding(end = 12.dp)
                )
                Text(
                    text = stringResource(title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
            }
            val loadFailure = state.loadFailure
            when {
                state.isLoading -> LoadingMessage(
                    R.string.goal_editor_loading,
                    GoalEditorTags.LOADING
                )

                state.notFound -> NotFoundMessage(actions.onBack)

                loadFailure != null -> LoadFailure(loadFailure, actions)

                else -> GoalWizard(
                    state = state,
                    actions = actions,
                    memory = memory,
                    onAddCards = { picking = true }
                )
            }
        }
    }
}

/** Leaving the form with changes not saved asks first, like the placement of a binder. */
@Composable
private fun LeaveDialog(actions: GoalEditorActions) {
    AlertDialog(
        onDismissRequest = actions.onKeepEditing,
        modifier = Modifier.testTag(GoalEditorTags.LEAVE_DIALOG),
        title = { Text(stringResource(R.string.goal_editor_leave_title)) },
        text = { Text(stringResource(R.string.goal_editor_leave_message)) },
        confirmButton = {
            DangerPill(
                onClick = actions.onDiscard,
                modifier = Modifier.testTag(GoalEditorTags.LEAVE_DISCARD)
            ) {
                Text(stringResource(R.string.goal_editor_leave_confirm))
            }
        },
        dismissButton = {
            SecondaryPill(
                onClick = actions.onKeepEditing,
                modifier = Modifier.testTag(GoalEditorTags.LEAVE_KEEP)
            ) {
                Text(stringResource(R.string.goal_editor_leave_keep))
            }
        }
    )
}

@Composable
private fun LoadingMessage(text: Int, tag: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag(tag).semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
        Text(stringResource(text))
    }
}

@Composable
private fun NotFoundMessage(onBack: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag(GoalEditorTags.NOT_FOUND)
    ) {
        ErrorBanner(stringResource(R.string.goal_editor_not_found))
        SecondaryPill(onClick = onBack, modifier = Modifier.testTag(GoalEditorTags.BACK)) {
            Text(stringResource(R.string.goal_editor_back))
        }
    }
}

@Composable
private fun LoadFailure(failure: RequestFailure, actions: GoalEditorActions) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag(GoalEditorTags.LOAD_ERROR)
    ) {
        ErrorBanner(stringResource(requestFailureMessage(failure)))
        SecondaryPill(
            onClick = actions.onRetryLoad,
            modifier = Modifier.testTag(GoalEditorTags.RETRY)
        ) {
            Text(stringResource(R.string.action_retry))
        }
        SecondaryPill(onClick = actions.onBack, modifier = Modifier.testTag(GoalEditorTags.BACK)) {
            Text(stringResource(R.string.goal_editor_back))
        }
    }
}

@Composable
internal fun SetChoice(state: GoalEditorUiState, actions: GoalEditorActions) {
    Text(
        text = stringResource(R.string.goal_set_label),
        style = MaterialTheme.typography.titleSmall
    )
    val failure = state.setsFailure
    when {
        state.isLoadingSets -> LoadingMessage(R.string.goal_set_loading, GoalEditorTags.SET_LOADING)

        failure != null -> Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag(GoalEditorTags.SET_ERROR)
        ) {
            ErrorBanner(stringResource(requestFailureMessage(failure)))
            SecondaryPill(
                onClick = actions.onRetrySets,
                modifier = Modifier.testTag(GoalEditorTags.SET_RETRY)
            ) {
                Text(stringResource(R.string.action_retry))
            }
        }

        else -> SearchableSets(state, actions)
    }
    state.setError?.let { ErrorBanner(stringResource(setErrorMessage(it))) }
    SetHintAndPriority(state, actions)
}

/**
 * The extensions of the catalog, narrowed as a name is typed (contains, whatever the case); the chosen one stays
 * shown even when it does not match.
 */
@Composable
private fun SearchableSets(state: GoalEditorUiState, actions: GoalEditorActions) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = state.sets.filter {
        it.id == state.setId || query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.goal_set_search)) },
            singleLine = true,
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth().testTag(GoalEditorTags.SET_SEARCH)
        )
        if (shown.isEmpty()) Text(stringResource(R.string.goal_set_search_empty))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.forEach { option ->
                ChoiceChip(
                    label = option.name,
                    selected = option.id == state.setId,
                    enabled = !state.isSaving,
                    tag = GoalEditorTags.set(option.id),
                    onClick = { actions.onSelectSet(option.id) }
                )
            }
        }
    }
}

@Composable
private fun SetHintAndPriority(state: GoalEditorUiState, actions: GoalEditorActions) {
    Text(
        text = stringResource(R.string.goal_set_hint),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag(GoalEditorTags.SET_HINT)
    )
    Text(
        text = stringResource(R.string.goal_default_priority_label),
        style = MaterialTheme.typography.titleSmall
    )
    PriorityChoice(
        selected = state.defaultPriority,
        enabled = !state.isSaving,
        tag = GoalEditorTags::defaultPriority,
        onSelect = actions.onSelectDefaultPriority
    )
}

/** One chip per priority; the chosen one is filled with the theme accent. */
@Composable
internal fun PriorityChoice(
    selected: Priority,
    enabled: Boolean,
    tag: (Priority) -> String,
    onSelect: (Priority) -> Unit
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Priority.entries.forEach { priority ->
            ChoiceChip(
                label = stringResource(priorityLabel(priority)),
                selected = priority == selected,
                enabled = enabled,
                tag = tag(priority),
                onClick = { onSelect(priority) }
            )
        }
    }
}

@Composable
internal fun ChoiceChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        ),
        modifier = Modifier.testTag(tag)
    )
}

// The error banner stays until the next attempt; every field keeps what the user typed.
@Composable
internal fun SaveSection(state: GoalEditorUiState, actions: GoalEditorActions) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.saveFailure?.let {
            Column(modifier = Modifier.testTag(GoalEditorTags.SAVE_ERROR)) {
                ErrorBanner(stringResource(requestFailureMessage(it)))
            }
        }
        BusyButton(
            text = stringResource(R.string.goal_save),
            busyText = stringResource(R.string.goal_saving),
            busy = state.isSaving,
            onClick = actions.onSave,
            modifier = Modifier.testTag(GoalEditorTags.SAVE)
        )
    }
}

/** The catalogue of « Ajouter des cartes »: one ViewModel, apart from the one of the Catalogue tab. */
private const val GOAL_CATALOGUE_KEY = "goal-catalogue"
