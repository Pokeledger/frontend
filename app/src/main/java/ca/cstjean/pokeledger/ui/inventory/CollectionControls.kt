package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.ui.common.FilterChipMenu
import ca.cstjean.pokeledger.ui.common.FilterOption
import ca.cstjean.pokeledger.ui.common.SearchPill
import ca.cstjean.pokeledger.ui.common.searchErrorMessage
import ca.cstjean.pokeledger.ui.common.searchFieldLabel

/** The search field of the inventory: a name or a national Pokédex number, chosen in the field. */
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

/** « Tri » chip: card name (default), or extension then collector number. */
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
