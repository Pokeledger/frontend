package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.QuantityFilter
import ca.cstjean.pokeledger.domain.inventory.QuantityInput
import ca.cstjean.pokeledger.domain.inventory.QuantityRules
import ca.cstjean.pokeledger.ui.common.FilterChipMenu
import ca.cstjean.pokeledger.ui.common.FilterOption
import ca.cstjean.pokeledger.ui.common.SearchPill
import ca.cstjean.pokeledger.ui.common.quantityErrorMessage
import ca.cstjean.pokeledger.ui.common.searchErrorMessage
import ca.cstjean.pokeledger.ui.common.searchFieldLabel

/** Test tags of the controls of a Collection list; [prefix] tells the tabs apart. */
class CollectionControlTags(prefix: String) {
    val search = "${prefix}_search"
    val field = "${prefix}_field"
    val sort = "${prefix}_sort"
    val quantity = "${prefix}_quantity"

    fun sortOption(sort: InventorySort) = "${this.sort}_${sort.name}"

    fun fieldOption(field: SearchField) = "${this.field}_$field"
}

/** Tags of the quantity dialog. */
object QuantityDialogTags {
    const val DIALOG = "quantity_dialog"
    const val EXACTLY = "quantity_mode_exactly"
    const val AT_LEAST = "quantity_mode_at_least"
    const val VALUE = "quantity_value"
    const val APPLY = "quantity_apply"
    const val CLEAR = "quantity_clear"
}

/** The search field of the inventory: a name or a national Pokédex number (Q15), chosen in the field. */
@Composable
internal fun CollectionSearchBar(
    filter: InventoryFilter,
    error: String?,
    actions: CollectionListActions,
    tags: CollectionControlTags,
    modifier: Modifier = Modifier.padding(horizontal = 16.dp)
) {
    val field = filter.field
    SearchPill(
        value = filter.text,
        onValueChange = actions.onTextChange,
        placeholder = stringResource(
            if (field == SearchField.POKEDEX_NUMBER) {
                R.string.search_hint_pokedex
            } else {
                R.string.inventory_search
            }
        ),
        tag = tags.search,
        error = error,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (field == SearchField.POKEDEX_NUMBER) {
                KeyboardType.Number
            } else {
                KeyboardType.Text
            }
        ),
        trailing = {
            FilterChipMenu(
                label = stringResource(searchFieldLabel(field)),
                selected = null,
                options = InventoryFilter.SEARCH_FIELDS.map {
                    FilterOption(it, stringResource(searchFieldLabel(it)))
                },
                onSelect = { chosen -> chosen?.let(actions.onFieldChange) },
                tag = tags.field,
                modifier = Modifier.padding(end = 8.dp)
            )
        },
        modifier = modifier,
        compact = true
    )
}

/** The error under the search field, or null. */
@Composable
internal fun inputErrorText(state: InventoryUiState): String? =
    state.inputError?.let { searchErrorMessage(it) }

/** « Tri » chip: card name (default), or extension then collector number (Q15). */
@Composable
internal fun SortChip(
    sort: InventorySort,
    onSort: (InventorySort) -> Unit,
    tags: CollectionControlTags
) {
    val label = stringResource(R.string.sort_label)
    val chosen = stringResource(sortLabel(sort))
    FilterChipMenu(
        label = "$label : $chosen",
        selected = null,
        options = LIST_SORTS.map { FilterOption(it, stringResource(sortLabel(it))) },
        onSelect = { it?.let(onSort) },
        tag = tags.sort
    )
}

// The orders of this chip (the Doubles tab); the Inventaire tab has its own buttons for the others.
private val LIST_SORTS = listOf(InventorySort.NAME, InventorySort.SET)

private fun sortLabel(sort: InventorySort): Int = when (sort) {
    InventorySort.SET -> R.string.sort_set
    else -> R.string.sort_name
}

/** « Quantité » chip: filled with the filter when one is set; opens [QuantityDialog]. */
@Composable
internal fun QuantityChip(
    quantity: QuantityFilter?,
    onQuantity: (QuantityFilter?) -> Unit,
    tags: CollectionControlTags,
    modifier: Modifier = Modifier,
    /** The chip fills the width it is given, its text centred (a row of chips of the same size). */
    fill: Boolean = false
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.filter_quantity)
    val text = when (quantity) {
        null -> label
        is QuantityFilter.Exactly -> stringResource(R.string.quantity_chip_exactly, quantity.value)
        is QuantityFilter.AtLeast -> stringResource(R.string.quantity_chip_at_least, quantity.value)
    }
    Surface(
        onClick = { open = true },
        shape = RoundedCornerShape(10.dp),
        color = if (quantity != null) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (quantity != null) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = modifier.testTag(tags.quantity).semantics { contentDescription = text }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                .padding(horizontal = if (fill) 6.dp else 18.dp, vertical = 8.dp)
        )
    }
    if (open) {
        QuantityDialog(
            current = quantity,
            onApply = {
                open = false
                onQuantity(it)
            },
            onDismiss = { open = false }
        )
    }
}

/** The quantity filter, in a dialog over the screen. Its content is [QuantityForm]. */
@Composable
internal fun QuantityDialog(
    current: QuantityFilter?,
    onApply: (QuantityFilter?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(QuantityDialogTags.DIALOG),
        title = { Text(stringResource(R.string.quantity_dialog_title)) },
        text = { QuantityForm(current, onApply) },
        confirmButton = {}
    )
}

/**
 * « Exactement » or « Au moins » a whole number of at least 1, per card **and** finish. An invalid number
 * stays with its message and applies nothing; « Effacer » removes the filter.
 */
@Composable
internal fun QuantityForm(
    current: QuantityFilter?,
    onApply: (QuantityFilter?) -> Unit,
    modifier: Modifier = Modifier
) {
    // Without a filter, the first choice (« Exactement ») is selected.
    var atLeast by rememberSaveable { mutableStateOf(current is QuantityFilter.AtLeast) }
    var text by rememberSaveable { mutableStateOf(current?.value?.toString() ?: "") }
    var showError by rememberSaveable { mutableStateOf(false) }
    val parsed = QuantityRules.parse(text)
    val error = (parsed as? QuantityInput.Invalid)?.takeIf { showError }?.error
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.quantity_dialog_message),
            style = MaterialTheme.typography.bodyMedium
        )
        Column(Modifier.selectableGroup()) {
            ModeOption(
                text = stringResource(R.string.quantity_mode_exactly),
                selected = !atLeast,
                onClick = { atLeast = false },
                tag = QuantityDialogTags.EXACTLY
            )
            ModeOption(
                text = stringResource(R.string.quantity_mode_at_least),
                selected = atLeast,
                onClick = { atLeast = true },
                tag = QuantityDialogTags.AT_LEAST
            )
        }
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                showError = false
            },
            label = { Text(stringResource(R.string.filter_quantity)) },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { { Text(stringResource(quantityErrorMessage(it))) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag(QuantityDialogTags.VALUE)
        )
        QuantityButtons(
            onClear = { onApply(null) },
            onApply = {
                when (parsed) {
                    is QuantityInput.Valid -> onApply(
                        if (atLeast) {
                            QuantityFilter.AtLeast(parsed.value)
                        } else {
                            QuantityFilter.Exactly(parsed.value)
                        }
                    )

                    is QuantityInput.Invalid -> showError = true
                }
            }
        )
    }
}

@Composable
private fun QuantityButtons(onClear: () -> Unit, onApply: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onClear, modifier = Modifier.testTag(QuantityDialogTags.CLEAR)) {
            Text(stringResource(R.string.quantity_clear))
        }
        TextButton(onClick = onApply, modifier = Modifier.testTag(QuantityDialogTags.APPLY)) {
            Text(stringResource(R.string.quantity_apply))
        }
    }
}

@Composable
private fun ModeOption(text: String, selected: Boolean, onClick: () -> Unit, tag: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .testTag(tag)
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text = text, modifier = Modifier.padding(start = 8.dp))
    }
}
