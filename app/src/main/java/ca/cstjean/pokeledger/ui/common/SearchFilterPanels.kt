package ca.cstjean.pokeledger.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CardSet

/** Same compact chip as the menus; its input opens below the row, keeping the list in view. */
@Composable
@Suppress("LongParameterList")
internal fun InputFilterChip(
    label: String,
    value: String?,
    tag: String,
    modifier: Modifier,
    height: Dp?,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (value == null) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            MaterialTheme.colorScheme.primary
        },
        contentColor = if (value == null) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onPrimary
        },
        modifier = modifier.then(
            if (height == null) {
                Modifier
            } else {
                Modifier.height(height)
            }
        ).testTag(tag)
    ) {
        Text(
            value ?: label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(
                horizontal = if (height == null) {
                    18.dp
                } else {
                    6.dp
                },
                vertical = 8.dp
            )
        )
    }
}

/** A number is applied explicitly; invalid input never sends a request. */
@Composable
internal fun PokemonNumberForm(current: Int?, onApply: (Int?) -> Unit) {
    var text by rememberSaveable(current) { mutableStateOf(current?.toString() ?: "") }
    val number = text.toIntOrNull()?.takeIf { it in 1..CardQuery.MAX_POKEDEX_NUMBER }
    val invalid = text.isNotEmpty() && (number == null || !text.all(Char::isDigit))
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.filter_pokemon_number)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            isError = invalid,
            supportingText = if (invalid) {
                {
                    Text(
                        stringResource(R.string.search_error_pokedex, CardQuery.MAX_POKEDEX_NUMBER)
                    )
                }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth().testTag("${FilterTags.POKEMON}_input")
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = {
                onApply(null)
            }, modifier = Modifier.testTag("${FilterTags.POKEMON}_all")) {
                Text(stringResource(R.string.quantity_clear))
            }
            TextButton(
                onClick = { onApply(number) },
                enabled = number != null && !invalid,
                modifier = Modifier.testTag("${FilterTags.POKEMON}_apply")
            ) { Text(stringResource(R.string.quantity_apply)) }
        }
    }
}

/** A dedicated picker: one searchable list, with the same readable rows as the catalogue. */
@Composable
@Suppress("LongParameterList") // The selection, its data and the loading/error slot.
internal fun SetSearchPanel(
    sets: List<CardSet>,
    ready: Boolean = true,
    selected: String? = null,
    modifier: Modifier = Modifier,
    status: (@Composable () -> Unit)? = null,
    onApply: (String?) -> Unit
) {
    var text by rememberSaveable { mutableStateOf("") }
    val matches = sets.filter { it.name.contains(text.trim(), ignoreCase = true) }
    Column(modifier.fillMaxSize().testTag("${FilterTags.SET}_picker")) {
        SetSearchField(text) { text = it }
        status?.invoke()
        LazyColumn(
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            item {
                SetChoice(
                    stringResource(R.string.filter_set_all),
                    selected == null,
                    true,
                    "${FilterTags.SET}_all",
                    { onApply(null) }
                )
            }
            items(matches, key = { it.id }) { set ->
                SetChoice(
                    set.name,
                    selected == set.id,
                    set.supported,
                    "${FilterTags.SET}_${set.id}"
                ) {
                    onApply(set.id)
                }
            }
            if (ready && matches.isEmpty()) {
                item {
                    Text(stringResource(R.string.search_empty), Modifier.padding(16.dp))
                }
            }
        }
    }
}

@Composable
private fun SetSearchField(text: String, onText: (String) -> Unit) {
    val clearSearch = stringResource(R.string.filter_set_clear_search)
    SearchPill(
        value = text,
        onValueChange = onText,
        placeholder = stringResource(R.string.filter_set_search),
        tag = "${FilterTags.SET}_search",
        trailing = if (text.isNotEmpty()) {
            {
                IconButton(
                    onClick = { onText("") },
                    modifier = Modifier.semantics { contentDescription = clearSearch }
                        .testTag("${FilterTags.SET}_clear_search")
                ) { Text("×", modifier = Modifier.clearAndSetSemantics {}) }
            }
        } else {
            null
        },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun SetChoice(
    name: String,
    checked: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(name, color = MaterialTheme.colorScheme.onSurface) },
        supportingContent = if (enabled) {
            null
        } else {
            { Text(stringResource(R.string.filter_set_unsupported)) }
        },
        trailingContent = {
            Text(if (checked) "✓" else "›", modifier = Modifier.clearAndSetSemantics {})
        },
        modifier = Modifier.fillMaxWidth().clickable(
            enabled = enabled,
            role = Role.Button,
            onClick = onClick
        )
            .semantics { selected = checked }.testTag(tag)
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
}
