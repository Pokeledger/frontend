package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R

@Composable
internal fun CatalogueExtensions(
    state: CatalogueListState<CatalogueExtension>,
    scroll: LazyListState,
    onOpen: (CatalogueExtension) -> Unit,
    onLoad: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier.fillMaxWidth().testTag("extensions"), state = scroll) {
        items(state.items, key = { it.id }) { extension ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .clickable(enabled = extension.supported, role = Role.Button) {
                        onOpen(extension)
                    }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CatalogueCircle()
                Column {
                    Text(catalogueValue(extension.name, R.string.extension_unnamed))
                    if (!extension.supported) {
                        Text(
                            stringResource(R.string.extension_unsupported),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        item {
            CataloguePageStatus(state, onLoad, R.string.catalogue_extensions_empty)
        }
    }
}

@Suppress("LongParameterList")
@Composable
internal fun CatalogueCards(
    state: CatalogueListState<CatalogueCard>,
    visible: List<CatalogueCard>,
    scroll: LazyListState,
    onOpen: (String) -> Unit,
    onLoad: () -> Unit,
    modifier: Modifier = Modifier,
    emptyRes: Int = R.string.catalogue_empty,
    tag: String = "cards"
) {
    LazyColumn(modifier.fillMaxWidth().testTag(tag), state = scroll) {
        items(visible, key = { it.id }) { card ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .clickable(role = Role.Button) { onOpen(card.id) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CatalogueArtwork(card, Modifier.width(48.dp))
                Column {
                    Text(
                        catalogueValue(card.name, R.string.card_unnamed),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        stringResource(
                            R.string.catalogue_card_metadata,
                            catalogueValue(card.extensionName),
                            catalogueValue(card.collectionNumber)
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        item {
            val noMatches = visible.isEmpty() && state.items.isNotEmpty()
            if (noMatches && !state.loading && state.error == null) {
                Text(stringResource(R.string.catalogue_empty), Modifier.padding(16.dp))
            }
            CataloguePageStatus(state, onLoad, emptyRes)
        }
    }
}

@Composable
private fun CatalogueCircle() {
    Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
}

@Composable
private fun <T> CataloguePageStatus(
    state: CatalogueListState<T>,
    onLoad: () -> Unit,
    emptyRes: Int
) {
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            state.loading -> CatalogueLoading()

            state.error != null -> CatalogueFailure(state.error, onLoad)

            state.items.isEmpty() && state.nextPage == null -> {
                Text(stringResource(emptyRes))
                Button(onClick = onLoad) { Text(stringResource(R.string.catalogue_retry)) }
            }

            state.nextPage != null -> Button(onClick = onLoad) {
                Text(stringResource(R.string.catalogue_more))
            }
        }
    }
}

@Composable
internal fun CatalogueLoading() {
    CircularProgressIndicator()
    Text(stringResource(R.string.catalogue_loading))
}

@Composable
internal fun CatalogueFailure(error: CatalogueError, onRetry: () -> Unit) {
    Text(stringResource(error.labelRes))
    Button(onClick = onRetry) { Text(stringResource(R.string.catalogue_retry)) }
}
