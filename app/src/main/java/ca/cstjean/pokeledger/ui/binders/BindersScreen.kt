package ca.cstjean.pokeledger.ui.binders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.binders.BinderRules
import ca.cstjean.pokeledger.domain.binders.BinderSummary
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PillButton
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/** Test tags of the binder list. */
object BindersTags {
    const val NEW = "binders_new"
    const val LOADING = "binders_loading"
    const val EMPTY = "binders_empty"
    const val ERROR = "binders_error"
    const val RETRY = "binders_retry"
    const val NOTICE = "binders_notice"
    const val LIST_ERROR = "binders_list_error"
    const val FORM = "binders_form"
    const val FORM_NAME = "binders_form_name"
    const val FORM_SAVE = "binders_form_save"
    const val FORM_CANCEL = "binders_form_cancel"
    const val FORM_ERROR = "binders_form_error"
    const val DELETE_DIALOG = "binders_delete_dialog"
    const val DELETE_CONFIRM = "binders_delete_confirm"
    const val DELETE_CANCEL = "binders_delete_cancel"
    const val DELETE_ERROR = "binders_delete_error"

    fun item(id: String) = "binders_item_$id"

    fun rename(id: String) = "binders_rename_$id"

    fun delete(id: String) = "binders_delete_$id"
}

/** Callbacks of [BindersScreen], grouped so the screen stays independent from the ViewModel. */
data class BindersActions(
    val onNew: () -> Unit = {},
    val onOpen: (BinderSummary) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRename: (BinderSummary) -> Unit = {},
    val onAskDelete: (BinderSummary) -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onCancelForm: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onCancelDelete: () -> Unit = {}
)

/** The Classeur tab of the Collection bound to [BindersViewModel]; the caller calls `open()` when it shows it. */
@Composable
fun BindersRoute(viewModel: BindersViewModel, onOpenBinder: (BinderSummary) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    BindersScreen(
        state = state,
        actions = BindersActions(
            onNew = viewModel::startCreate,
            onOpen = onOpenBinder,
            onRetry = viewModel::refresh,
            onRename = viewModel::startRename,
            onAskDelete = viewModel::askDelete,
            onNameChange = viewModel::onNameChange,
            onSave = viewModel::saveForm,
            onCancelForm = viewModel::cancelForm,
            onConfirmDelete = viewModel::confirmDelete,
            onCancelDelete = viewModel::cancelDelete
        )
    )
}

@Composable
fun BindersScreen(state: BindersUiState, actions: BindersActions, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.binders_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            PillButton(
                text = stringResource(R.string.binders_new),
                onClick = actions.onNew,
                tag = BindersTags.NEW
            )
        }
        state.notice?.let { notice ->
            Text(
                text = stringResource(noticeMessage(notice)),
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag(BindersTags.NOTICE)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        state.form?.let { BinderFormPanel(it, actions) }
        BindersContent(state, actions)
    }
    state.pendingDelete?.let { BinderDeleteDialog(it, state, actions) }
}

@Composable
private fun BindersContent(state: BindersUiState, actions: BindersActions) {
    val failure = state.failure
    when {
        state.isLoading ->
            LoadingLine(stringResource(R.string.binders_loading), BindersTags.LOADING)

        state.binders.isEmpty() && failure != null ->
            FailureWithRetry(failure, actions.onRetry, BindersTags.ERROR, BindersTags.RETRY)

        state.binders.isEmpty() -> InfoPanel(
            title = stringResource(R.string.binders_empty_title),
            message = stringResource(R.string.binders_empty_message),
            tag = BindersTags.EMPTY
        )

        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.binders, key = { it.id }) { binder -> BinderCard(binder, actions) }
            state.failure?.let { problem ->
                item {
                    ErrorBanner(
                        text = stringResource(requestFailureMessage(problem)),
                        modifier = Modifier.padding(
                            horizontal = 16.dp
                        ).testTag(BindersTags.LIST_ERROR)
                    )
                }
            }
        }
    }
}

@Composable
private fun BinderCard(binder: BinderSummary, actions: BindersActions) {
    Surface(
        onClick = { actions.onOpen(binder) },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag(BindersTags.item(binder.id))
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = binder.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = pluralStringResource(
                    R.plurals.binders_card_count,
                    binder.cardCount,
                    binder.cardCount
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    onClick = { actions.onRename(binder) },
                    modifier = Modifier.testTag(BindersTags.rename(binder.id))
                ) {
                    Text(
                        text = stringResource(R.string.binders_rename),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                TextButton(
                    onClick = { actions.onAskDelete(binder) },
                    modifier = Modifier.testTag(BindersTags.delete(binder.id))
                ) {
                    Text(
                        text = stringResource(R.string.binders_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

/**
 * Name of a new binder, or of one being renamed, in a panel above the list (a text field in a dialog window
 * is awkward with the keyboard, and the list stays in view). The typed name stays, whatever the answer.
 */
@Composable
private fun BinderFormPanel(form: BinderForm, actions: BindersActions) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(BindersTags.FORM)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(
                    if (form.isRenaming) {
                        R.string.binders_rename_title
                    } else {
                        R.string.binders_new_title
                    }
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            CardTextField(
                value = form.name,
                onValueChange = actions.onNameChange,
                label = stringResource(R.string.binders_name_label),
                tag = BindersTags.FORM_NAME,
                error = form.error?.let { stringResource(nameErrorMessage(it)) },
                hint = stringResource(R.string.binders_name_hint, BinderRules.NAME_MAX),
                enabled = !form.isSaving,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onDone = actions.onSave
            )
            form.failure?.let {
                Column(modifier = Modifier.testTag(BindersTags.FORM_ERROR)) {
                    ErrorBanner(stringResource(requestFailureMessage(it)))
                }
            }
            FormButtons(form, actions)
        }
    }
}

@Composable
private fun FormButtons(form: BinderForm, actions: BindersActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = actions.onSave,
            enabled = !form.isSaving,
            modifier = Modifier.testTag(BindersTags.FORM_SAVE)
        ) {
            Text(
                stringResource(
                    if (form.isSaving) R.string.binders_saving else R.string.binders_save
                )
            )
        }
        TextButton(
            onClick = actions.onCancelForm,
            enabled = !form.isSaving,
            modifier = Modifier.testTag(BindersTags.FORM_CANCEL)
        ) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}

/** Deleting asks first, and says what stays: the cards remain in the inventory. */
@Composable
private fun BinderDeleteDialog(
    binder: BinderSummary,
    state: BindersUiState,
    actions: BindersActions
) {
    AlertDialog(
        onDismissRequest = actions.onCancelDelete,
        modifier = Modifier.testTag(BindersTags.DELETE_DIALOG),
        title = { Text(stringResource(R.string.binders_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.binders_delete_message, binder.name))
                state.deleteFailure?.let {
                    Column(modifier = Modifier.testTag(BindersTags.DELETE_ERROR)) {
                        ErrorBanner(stringResource(requestFailureMessage(it)))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = actions.onConfirmDelete,
                enabled = !state.isDeleting,
                modifier = Modifier.testTag(BindersTags.DELETE_CONFIRM)
            ) {
                Text(
                    stringResource(
                        if (state.isDeleting) {
                            R.string.binders_deleting
                        } else {
                            R.string.binders_delete_confirm
                        }
                    )
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = actions.onCancelDelete,
                enabled = !state.isDeleting,
                modifier = Modifier.testTag(BindersTags.DELETE_CANCEL)
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun BindersScreenPreview() {
    PokeLedgerTheme {
        BindersScreen(
            state = BindersUiState(
                binders = listOf(
                    BinderSummary("1", "Famille Évoli", 2),
                    BinderSummary("2", "À échanger", 0)
                ),
                isLoading = false
            ),
            actions = BindersActions()
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun BindersScreenEmptyDarkPreview() {
    PokeLedgerTheme(darkTheme = true) {
        BindersScreen(state = BindersUiState(isLoading = false), actions = BindersActions())
    }
}
