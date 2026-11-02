package ca.cstjean.pokeledger.ui.catalogue

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import ca.cstjean.pokeledger.R

@Composable
fun CatalogueScreen(
    modifier: Modifier = Modifier,
    model: CatalogueViewModel = viewModel(),
    search: CatalogueSearchViewModel = viewModel()
) {
    val extensionScroll = rememberLazyListState()
    val cardScroll = rememberLazyListState()
    val searchScroll = rememberLazyListState()
    val extension = model.selectedExtension
    val detailId = model.detail.id
    val context = extension?.let { "${it.id}:${model.category?.name}" }
    var scrollContext by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(context) {
        if (scrollContext != context) {
            scrollContext = context
            if (context != null) cardScroll.scrollToItem(0)
        }
    }
    val searchContext = search.submitted?.toString()
    var searchScrollContext by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(searchContext) {
        if (searchScrollContext != searchContext) {
            searchScrollContext = searchContext
            searchScroll.scrollToItem(0)
        }
    }
    LaunchedEffect(model.scenario) { search.useScenario(model.scenario) }
    BackHandler(enabled = extension != null || detailId != null || search.active) {
        if (extension != null || detailId != null) model.back() else search.reset()
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = { CatalogueNavigationPlaceholder() }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            CatalogueHeading(model)
            when {
                detailId != null -> CatalogueDetail(model.detail, onRetry = {
                    model.openCard(detailId)
                })

                extension != null -> CatalogueCardBrowser(model, cardScroll, Modifier.weight(1f))

                else -> CatalogueHome(
                    model = model,
                    search = search,
                    scrolls = extensionScroll to searchScroll,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** Search panel above either the extensions or the search results. */
@Composable
private fun CatalogueHome(
    model: CatalogueViewModel,
    search: CatalogueSearchViewModel,
    scrolls: Pair<LazyListState, LazyListState>,
    modifier: Modifier
) {
    Column(modifier) {
        CatalogueSearchPanel(search, model.extensions.items)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (search.active) {
            CatalogueSearchResults(
                search = search,
                scroll = scrolls.second,
                onOpen = model::openCard,
                modifier = Modifier.weight(1f)
            )
        } else {
            CatalogueExtensions(
                state = model.extensions,
                scroll = scrolls.first,
                onOpen = model::openExtension,
                onLoad = model::loadExtensions,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CatalogueCardBrowser(
    model: CatalogueViewModel,
    scroll: LazyListState,
    modifier: Modifier
) {
    val filters = model.filters
    Column(modifier) {
        CatalogueSearch(filters.query, onQueryChange = {
            model.updateFilters(filters.copy(query = it))
        })
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        CatalogueCardFilters(model)
        CatalogueFilter(
            label = stringResource(R.string.filter_category),
            selected = model.category,
            options = CardCategory.entries,
            optionLabel = { stringResource(it.labelRes) },
            onSelect = model::selectCategory,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        if (model.cards.nextPage != null && filters.active) {
            Text(
                stringResource(R.string.catalogue_loaded_filters),
                Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodySmall
            )
        }
        CatalogueCards(
            state = model.cards,
            visible = filterCatalogue(
                model.cards.items,
                filters.query,
                filters.rarity,
                filters.finish
            ),
            scroll = scroll,
            onOpen = model::openCard,
            onLoad = model::loadCards,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CatalogueCardFilters(model: CatalogueViewModel) {
    val filters = model.filters
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        CatalogueFilter(
            label = stringResource(R.string.filter_extension),
            selected = model.selectedExtension,
            options = model.extensions.items.filter { it.supported },
            optionLabel = { catalogueValue(it.name) },
            onSelect = { extension ->
                if (extension == null) model.back() else model.openExtension(extension)
            },
            modifier = Modifier.weight(1f)
        )
        CatalogueFilter(
            label = stringResource(R.string.filter_rarity),
            selected = filters.rarity,
            options = CardRarity.entries,
            optionLabel = { stringResource(it.labelRes) },
            onSelect = { model.updateFilters(filters.copy(rarity = it)) },
            modifier = Modifier.weight(1f)
        )
        CatalogueFilter(
            label = stringResource(R.string.filter_finish),
            selected = filters.finish,
            options = CardFinish.entries,
            optionLabel = { stringResource(it.labelRes) },
            onSelect = { model.updateFilters(filters.copy(finish = it)) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CatalogueHeading(model: CatalogueViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.catalogue_title), fontSize = 18.sp)
            model.selectedExtension?.let {
                Text(
                    catalogueValue(it.name),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        if (model.selectedExtension != null || model.detail.id != null) {
            TextButton(onClick = model::back) { Text(stringResource(R.string.catalogue_back)) }
        }
    }
    CatalogueFilter(
        label = stringResource(R.string.mock_label),
        selected = model.scenario,
        options = MockScenario.entries,
        optionLabel = { stringResource(it.labelRes) },
        onSelect = { model.selectScenario(it ?: MockScenario.Success) },
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}
