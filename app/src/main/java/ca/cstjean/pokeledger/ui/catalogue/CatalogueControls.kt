package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R

@Composable
internal fun CatalogueSearch(query: String, onQueryChange: (String) -> Unit) {
    val label = stringResource(R.string.catalogue_search)
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, bottom = 12.dp)
            .fillMaxWidth().heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.secondary)
            .semantics { contentDescription = label },
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSecondary
        ),
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSecondary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        decorationBox = { innerTextField ->
            Box(
                Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) Text(label, style = MaterialTheme.typography.bodyMedium)
                innerTextField()
            }
        }
    )
}

@Suppress("LongParameterList")
@Composable
internal fun <T> CatalogueFilter(
    label: String,
    selected: T?,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onSelect: (T?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val selectionLabel = selected?.let { optionLabel(it) }
    val description = if (selectionLabel == null) label else "$label: $selectionLabel"
    Box(modifier) {
        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .semantics { contentDescription = description }
                .clickable(role = Role.Button) { expanded = true },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(
                        MaterialTheme.colorScheme.secondary
                    ).padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = selectionLabel ?: label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondary
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.filter_all)) },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

// The PDF does not assign destinations to these circles; no other feature is mocked.
@Composable
internal fun CatalogueNavigationPlaceholder(
    navigationInsets: WindowInsets = WindowInsets.navigationBars
) {
    Row(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)
            .windowInsetsPadding(navigationInsets)
            .padding(horizontal = 16.dp).height(72.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(NAVIGATION_PLACEHOLDER_COUNT) {
            Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}

private const val NAVIGATION_PLACEHOLDER_COUNT = 5

@Composable
internal fun catalogueValue(value: String?, fallbackRes: Int = R.string.data_unavailable): String =
    value?.takeIf { it.isNotBlank() } ?: stringResource(fallbackRes)
