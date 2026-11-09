@file:Suppress("TooManyFunctions") // A Compose screen: one small composable per part.

package ca.cstjean.pokeledger.ui.goals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/** Test tags of the goal form. */
object GoalEditorTags {
    const val BACK = "goal_back"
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
    const val QUERY = "goal_query"
    const val SEARCH = "goal_search"
    const val SEARCH_EMPTY = "goal_search_empty"
    const val SEARCH_ERROR = "goal_search_error"
    const val SEARCH_RETRY = "goal_search_retry"
    const val MORE = "goal_more"
    const val DUPLICATE = "goal_duplicate"
    const val SAVE = "goal_save"
    const val SAVE_ERROR = "goal_save_error"

    fun kind(kind: GoalKind) = "goal_kind_${kind.apiValue}"

    fun set(id: String) = "goal_set_$id"

    fun defaultPriority(priority: Priority) = "goal_default_priority_${priority.apiValue}"

    fun result(cardId: String) = "goal_result_$cardId"

    fun add(cardId: String) = "goal_add_$cardId"

    fun target(cardId: String) = "goal_target_$cardId"

    fun status(cardId: String) = "goal_status_$cardId"

    fun quantity(cardId: String) = "goal_quantity_$cardId"

    fun priority(cardId: String, priority: Priority) =
        "goal_priority_${cardId}_${priority.apiValue}"

    fun remove(cardId: String) = "goal_remove_$cardId"
}

/** Callbacks of [GoalEditorScreen], grouped so the screen stays independent from the ViewModel. */
data class GoalEditorActions(
    val onBack: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onSelectKind: (GoalKind) -> Unit = {},
    val onSelectSet: (String) -> Unit = {},
    val onRetrySets: () -> Unit = {},
    val onSelectDefaultPriority: (Priority) -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onSearch: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onAddCard: (CatalogCard) -> Unit = {},
    val onQuantityChange: (String, String) -> Unit = { _, _ -> },
    val onPriorityChange: (String, Priority) -> Unit = { _, _ -> },
    val onRemove: (String) -> Unit = {},
    val onSave: () -> Unit = {}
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
    BackHandler(enabled = !state.isSaving, onBack = onClose)
    GoalEditorScreen(
        state = state,
        actions = GoalEditorActions(
            onBack = onClose,
            onRetryLoad = viewModel::retryLoad,
            onNameChange = viewModel::onNameChange,
            onSelectKind = viewModel::selectKind,
            onSelectSet = viewModel::selectSet,
            onRetrySets = viewModel::retrySets,
            onSelectDefaultPriority = viewModel::selectDefaultPriority,
            onQueryChange = viewModel::onQueryChange,
            onSearch = viewModel::search,
            onLoadMore = viewModel::loadMore,
            onAddCard = viewModel::addCard,
            onQuantityChange = viewModel::onQuantityChange,
            onPriorityChange = viewModel::onPriorityChange,
            onRemove = viewModel::removeTarget,
            onSave = viewModel::save
        )
    )
}

@Composable
fun GoalEditorScreen(
    state: GoalEditorUiState,
    actions: GoalEditorActions,
    modifier: Modifier = Modifier
) {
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
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            val loadFailure = state.loadFailure
            when {
                state.isLoading -> LoadingMessage(
                    R.string.goal_editor_loading,
                    GoalEditorTags.LOADING
                )

                state.notFound -> NotFoundMessage(actions.onBack)

                loadFailure != null -> LoadFailure(loadFailure, actions)

                else -> GoalForm(state, actions)
            }
        }
    }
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
        OutlinedButton(onClick = onBack, modifier = Modifier.testTag(GoalEditorTags.BACK)) {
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
        OutlinedButton(
            onClick = actions.onRetryLoad,
            modifier = Modifier.testTag(GoalEditorTags.RETRY)
        ) {
            Text(stringResource(R.string.action_retry))
        }
        OutlinedButton(onClick = actions.onBack, modifier = Modifier.testTag(GoalEditorTags.BACK)) {
            Text(stringResource(R.string.goal_editor_back))
        }
    }
}

@Composable
private fun GoalForm(state: GoalEditorUiState, actions: GoalEditorActions) {
    val listState = rememberLazyListState()
    val nameFocus = remember { FocusRequester() }
    val quantityFocus = remember { mutableMapOf<String, FocusRequester>() }
    // A save refused because of a field: the form goes to the first one to fix, and puts the cursor in it.
    LaunchedEffect(state.refusedSaves) {
        if (state.refusedSaves == 0) return@LaunchedEffect
        val badTarget = state.targets.firstOrNull { it.error != null }
        when {
            state.nameError != null -> {
                listState.scrollToItem(0)
                runCatching { nameFocus.requestFocus() }
            }

            state.setError != null -> listState.scrollToItem(0)

            badTarget != null -> {
                listState.scrollToItem(targetItemIndex(state, badTarget.card.id))
                withFrameNanos { }
                runCatching { quantityFocus[badTarget.card.id]?.requestFocus() }
            }
        }
    }
    LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { HeaderFields(state, actions, nameFocus) }
        targetsSection(state, actions) { cardId ->
            quantityFocus.getOrPut(cardId) { FocusRequester() }
        }
        searchSection(state, actions)
        item { SaveSection(state, actions) }
    }
}

@Composable
private fun HeaderFields(
    state: GoalEditorUiState,
    actions: GoalEditorActions,
    nameFocus: FocusRequester
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        } else {
            KindChoice(state, actions)
        }
        if (state.kind == GoalKind.SET && !state.isEditing) SetChoice(state, actions)
    }
}

@Composable
private fun KindChoice(state: GoalEditorUiState, actions: GoalEditorActions) {
    Text(
        text = stringResource(R.string.goal_kind_label),
        style = MaterialTheme.typography.titleSmall
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GoalKind.entries.forEach { kind ->
            ChoiceChip(
                label = stringResource(kindLabel(kind)),
                selected = kind == state.kind,
                enabled = !state.isSaving,
                tag = GoalEditorTags.kind(kind),
                onClick = { actions.onSelectKind(kind) }
            )
        }
    }
}

@Composable
private fun SetChoice(state: GoalEditorUiState, actions: GoalEditorActions) {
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
            OutlinedButton(
                onClick = actions.onRetrySets,
                modifier = Modifier.testTag(GoalEditorTags.SET_RETRY)
            ) {
                Text(stringResource(R.string.action_retry))
            }
        }

        else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.sets.forEach { option ->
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
    state.setError?.let { ErrorBanner(stringResource(setErrorMessage(it))) }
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
private fun SaveSection(state: GoalEditorUiState, actions: GoalEditorActions) {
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
