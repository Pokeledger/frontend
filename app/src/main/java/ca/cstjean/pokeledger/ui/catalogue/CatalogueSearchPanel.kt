package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R

/** Search bar, search type and combinable filters shown above the extensions. */
@Composable
internal fun CatalogueSearchPanel(search: CatalogueSearchViewModel, modifier: Modifier = Modifier) {
    val query = search.query
    val error = search.inputError?.let { stringResource(it.labelRes, it.limit) }
    Column(modifier.fillMaxWidth()) {
        CatalogueSearchInput(query.text, query.field, error, search::updateText)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.search_by),
                style = MaterialTheme.typography.labelMedium
            )
            CatalogueSearchField.entries.forEach { field ->
                FilterChip(
                    selected = query.field == field,
                    onClick = { search.selectField(field) },
                    label = { Text(stringResource(field.labelRes)) }
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CatalogueExtensionFilter(search, Modifier.weight(1f))
            CatalogueFilter(
                label = stringResource(R.string.filter_category),
                selected = query.category,
                options = CardCategory.entries,
                optionLabel = { stringResource(it.labelRes) },
                onSelect = search::selectCategory,
                modifier = Modifier.weight(1f)
            )
        }
        if (search.active) {
            TextButton(
                onClick = search::reset,
                modifier = Modifier.align(Alignment.End).padding(end = 8.dp)
            ) { Text(stringResource(R.string.search_reset)) }
        }
    }
}

@Composable
private fun CatalogueExtensionFilter(search: CatalogueSearchViewModel, modifier: Modifier) {
    val state = search.extensionOptions
    val failure = state.error
    when {
        state.loading -> Text(
            stringResource(R.string.search_extensions_loading),
            modifier.heightIn(min = 48.dp),
            style = MaterialTheme.typography.bodySmall
        )

        failure != null -> {
            val message = stringResource(failure.labelRes)
            TextButton(
                onClick = search::loadExtensionOptions,
                modifier = modifier.semantics { error(message) }
            ) {
                Text(
                    stringResource(R.string.search_extensions_retry),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        else -> CatalogueFilter(
            label = stringResource(R.string.filter_extension),
            selected = state.items.find { it.id == search.query.extensionId },
            options = state.items,
            optionLabel = { catalogueValue(it.name) },
            onSelect = { search.selectExtension(it?.id) },
            modifier = modifier
        )
    }
}

@Composable
private fun CatalogueSearchInput(
    text: String,
    field: CatalogueSearchField,
    error: String?,
    onTextChange: (String) -> Unit
) {
    val label = stringResource(field.hintRes)
    Column(Modifier.padding(start = 32.dp, end = 32.dp, bottom = 8.dp)) {
        BasicTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.secondary)
                .semantics {
                    contentDescription = label
                    if (error != null) error(error)
                },
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSecondary
            ),
            singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSecondary),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (field == CatalogueSearchField.PokedexNumber) {
                    KeyboardType.Number
                } else {
                    KeyboardType.Text
                },
                imeAction = ImeAction.Search
            ),
            decorationBox = { innerTextField ->
                Box(
                    Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (text.isEmpty()) Text(label, style = MaterialTheme.typography.bodyMedium)
                    innerTextField()
                }
            }
        )
        if (error != null) {
            Text(
                error,
                Modifier.padding(top = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

/** Results of the server-side search; replaces the extension list while a search is active. */
@Composable
internal fun CatalogueSearchResults(
    search: CatalogueSearchViewModel,
    scroll: LazyListState,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (search.inputError != null) return
    CatalogueCards(
        state = search.results,
        visible = search.results.items,
        scroll = scroll,
        onOpen = onOpen,
        onLoad = search::loadMore,
        modifier = modifier,
        emptyRes = R.string.search_empty,
        tag = "search-results"
    )
}
