@file:Suppress("TooManyFunctions") // The binders: the list, its covers, the form and the deletion.

package ca.cstjean.pokeledger.ui.binders

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.binders.BinderColors
import ca.cstjean.pokeledger.domain.binders.BinderRules
import ca.cstjean.pokeledger.domain.binders.BinderSummary
import ca.cstjean.pokeledger.ui.common.BusyLabel
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PillButton
import ca.cstjean.pokeledger.ui.common.PrimaryPill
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
    const val LIST = "binders_list"
    const val LIST_ERROR = "binders_list_error"
    const val FORM = "binders_form"
    const val FORM_NAME = "binders_form_name"
    const val FORM_SAVE = "binders_form_save"
    const val FORM_CANCEL = "binders_form_cancel"
    const val FORM_ERROR = "binders_form_error"
    const val FORM_COLOR = "binders_form_color"
    const val DELETE_DIALOG = "binders_delete_dialog"
    const val DELETE_CONFIRM = "binders_delete_confirm"
    const val DELETE_CANCEL = "binders_delete_cancel"
    const val DELETE_ERROR = "binders_delete_error"

    fun item(id: String) = "binders_item_$id"

    fun rename(id: String) = "binders_rename_$id"

    fun delete(id: String) = "binders_delete_$id"

    fun menu(id: String) = "binders_menu_$id"
}

/** Callbacks of [BindersScreen], grouped so the screen stays independent from the ViewModel. */
data class BindersActions(
    val onNew: () -> Unit = {},
    val onOpen: (BinderSummary) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRename: (BinderSummary) -> Unit = {},
    val onAskDelete: (BinderSummary) -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onColorChange: (String?) -> Unit = {},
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
            onColorChange = viewModel::onColorChange,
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
    if (state.isLoading && state.binders.isNotEmpty()) {
        LoadingLine(stringResource(R.string.binders_loading), BindersTags.LOADING)
    }
    when {
        state.isLoading && state.binders.isEmpty() ->
            LoadingLine(stringResource(R.string.binders_loading), BindersTags.LOADING)

        state.binders.isEmpty() && failure != null ->
            FailureWithRetry(failure, actions.onRetry, BindersTags.ERROR, BindersTags.RETRY)

        state.binders.isEmpty() -> InfoPanel(
            title = stringResource(R.string.binders_empty_title),
            message = stringResource(R.string.binders_empty_message),
            tag = BindersTags.EMPTY
        )

        // The binders side by side, like covers on a shelf (P2A26E1-152): two per line.
        else -> LazyVerticalGrid(
            columns = GridCells.Fixed(COVER_COLUMNS),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().testTag(BindersTags.LIST)
        ) {
            items(state.binders, key = { it.id }) { binder -> BinderCover(binder, actions) }
            state.failure?.let { problem ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ErrorBanner(
                        text = stringResource(requestFailureMessage(problem)),
                        modifier = Modifier.testTag(BindersTags.LIST_ERROR)
                    )
                }
            }
        }
    }
}

/**
 * A binder drawn as a cover: a coloured spine, a stack of card frames, its name and how many cards it holds.
 * Pressing it opens the binder; « ⋮ » holds Renommer and Supprimer, out of the way of the opening.
 */
@Composable
private fun BinderCover(binder: BinderSummary, actions: BindersActions) {
    val accent = binder.color?.let(::parseBinderColor) ?: coverAccent(binder.id)
    Surface(
        onClick = { actions.onOpen(binder) },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(BindersTags.item(binder.id))
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            // The spine of the binder.
            Box(
                modifier = Modifier
                    .width(10.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    CoverPockets(accent, Modifier.weight(1f).padding(top = 8.dp))
                    BinderMenu(binder, actions)
                }
                Text(
                    text = binder.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 12.dp)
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
            }
        }
    }
}

// Three small card frames, the pockets of a binder page: a picture of what a binder is, without data.
@Composable
private fun CoverPockets(accent: Color, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(POCKETS) {
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .aspectRatio(CARD_RATIO)
                    .clip(RoundedCornerShape(3.dp))
                    .background(accent.copy(alpha = POCKET_ALPHA))
            )
        }
    }
}

@Composable
private fun BinderMenu(binder: BinderSummary, actions: BindersActions) {
    var open by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.binders_actions, binder.name)
    Box {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.testTag(BindersTags.menu(binder.id))
        ) {
            Icon(painter = painterResource(R.drawable.ic_more_vert), contentDescription = label)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.binders_rename)) },
                onClick = {
                    open = false
                    actions.onRename(binder)
                },
                modifier = Modifier.testTag(BindersTags.rename(binder.id))
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.binders_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    open = false
                    actions.onAskDelete(binder)
                },
                modifier = Modifier.testTag(BindersTags.delete(binder.id))
            )
        }
    }
}

// Each binder keeps its colour (from its id), taken among the colours of the theme.
@Composable
private fun coverAccent(id: String): Color {
    val colors = MaterialTheme.colorScheme
    val palette = listOf(colors.primary, colors.secondary, colors.tertiary, colors.error)
    return palette[(id.hashCode() and Int.MAX_VALUE) % palette.size]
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
            BinderColorPicker(
                form.color,
                enabled = !form.isSaving,
                onChange = actions.onColorChange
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
        PrimaryPill(
            onClick = actions.onSave,
            enabled = !form.isSaving,
            modifier = Modifier.testTag(BindersTags.FORM_SAVE)
        ) {
            BusyLabel(
                stringResource(
                    if (form.isSaving) R.string.binders_saving else R.string.binders_save
                ),
                busy = form.isSaving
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
            PrimaryPill(
                onClick = actions.onConfirmDelete,
                enabled = !state.isDeleting,
                modifier = Modifier.testTag(BindersTags.DELETE_CONFIRM)
            ) {
                BusyLabel(
                    stringResource(
                        if (state.isDeleting) {
                            R.string.binders_deleting
                        } else {
                            R.string.binders_delete_confirm
                        }
                    ),
                    busy = state.isDeleting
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

private const val COVER_COLUMNS = 2
private const val POCKETS = 3
private const val CARD_RATIO = 5f / 7f
private const val POCKET_ALPHA = 0.35f

/** `#RRGGBB` of the palette as a colour; null when it cannot be read (the default accent is used). */
internal fun parseBinderColor(hex: String): Color? = hex.removePrefix("#").takeIf {
    it.length ==
        HEX_DIGITS
}
    ?.toLongOrNull(radix = HEX_RADIX)?.let { Color(OPAQUE or it) }

private const val HEX_DIGITS = 6
private const val HEX_RADIX = 16
private const val OPAQUE = 0xFF000000

/**
 * The colours of a binder (N1, palette chosen by the PO) and « Par défaut »: one choice at a time, each named for
 * screen readers, the chosen one ringed.
 */
@Composable
private fun BinderColorPicker(selected: String?, enabled: Boolean, onChange: (String?) -> Unit) {
    val names = androidx.compose.ui.res.stringArrayResource(R.array.binder_color_names)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.binder_color_label),
            style = MaterialTheme.typography.labelLarge
        )
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag(BindersTags.FORM_COLOR)
        ) {
            ColorSwatch(
                color = null,
                name = stringResource(R.string.binder_color_default),
                selected = selected == null,
                enabled = enabled,
                onClick = { onChange(null) }
            )
            BinderColors.palette.forEachIndexed { index, hex ->
                ColorSwatch(
                    color = hex,
                    name = names.getOrElse(index) { hex },
                    selected = selected == hex,
                    enabled = enabled,
                    onClick = { onChange(hex) }
                )
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    color: String?,
    name: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val fill = color?.let(::parseBinderColor) ?: MaterialTheme.colorScheme.surfaceVariant
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.outline
                },
                shape = androidx.compose.foundation.shape.CircleShape
            )
            .background(fill)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics { contentDescription = name }
            .testTag("${BindersTags.FORM_COLOR}_${color ?: "default"}")
    ) {
        if (selected) {
            Text(
                "✓",
                color = if (color ==
                    null
                ) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    Color.White
                }
            )
        }
    }
}
