package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardFilterActions
import ca.cstjean.pokeledger.ui.common.CardFilterRow
import ca.cstjean.pokeledger.ui.common.CardFilterValues
import ca.cstjean.pokeledger.ui.common.CardLine
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.FilterChipMenu
import ca.cstjean.pokeledger.ui.common.FilterOption
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SearchPill
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import ca.cstjean.pokeledger.ui.common.searchErrorMessage
import ca.cstjean.pokeledger.ui.common.searchFieldHint
import ca.cstjean.pokeledger.ui.common.searchFieldLabel
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/** Test tags of the catalogue. */
object CatalogueTags {
    const val SEARCH = "catalogue_search"
    const val FIELD = "catalogue_field"
    const val LOADING = "catalogue_loading"
    const val ERROR = "catalogue_error"
    const val RETRY = "catalogue_retry"
    const val EMPTY = "catalogue_empty"
    const val RESET = "catalogue_reset"
    const val MORE = "catalogue_more"
    const val SETS_RETRY = "catalogue_sets_retry"

    fun card(id: String) = "catalogue_card_$id"
}

/** Callbacks of [CatalogueScreen], grouped so the screen stays independent from the ViewModel. */
data class CatalogueActions(
    val onTextChange: (String) -> Unit = {},
    val onFieldChange: (SearchField) -> Unit = {},
    val onSetChange: (String?) -> Unit = {},
    val onRarityChange: (String?) -> Unit = {},
    val onFinishChange: (Finish?) -> Unit = {},
    val onCategoryChange: (CardCategory?) -> Unit = {},
    val onReset: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRetrySets: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onOpenCard: (CatalogCard) -> Unit = {}
)

@Composable
fun CatalogueRoute(viewModel: CatalogueViewModel, onOpenCard: (CatalogCard) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CatalogueScreen(
        state = state,
        actions = CatalogueActions(
            onTextChange = viewModel::onTextChange,
            onFieldChange = viewModel::onFieldChange,
            onSetChange = viewModel::onSetChange,
            onRarityChange = viewModel::onRarityChange,
            onFinishChange = viewModel::onFinishChange,
            onCategoryChange = viewModel::onCategoryChange,
            onReset = viewModel::reset,
            onRetry = viewModel::retry,
            onRetrySets = viewModel::retrySets,
            onLoadMore = viewModel::loadMore,
            onOpenCard = onOpenCard
        )
    )
}

/** The catalogue of the Évoli mock-up: search, filters, then the cards, page by page. */
@Composable
fun CatalogueScreen(
    state: CatalogueUiState,
    actions: CatalogueActions,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.catalogue_title))
        SearchBar(state, actions)
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        CardFilterRow(
            values = CardFilterValues(
                sets = state.sets,
                setId = state.query.setId,
                rarity = state.query.rarity,
                finish = state.query.finish,
                category = state.query.category
            ),
            actions = CardFilterActions(
                onSet = actions.onSetChange,
                onRarity = actions.onRarityChange,
                onFinish = actions.onFinishChange,
                onCategory = actions.onCategoryChange
            ),
            modifier = Modifier.padding(top = 8.dp)
        )
        state.setsFailure?.let {
            TextButton(
                onClick = actions.onRetrySets,
                modifier = Modifier.padding(horizontal = 8.dp).testTag(CatalogueTags.SETS_RETRY)
            ) {
                Text(
                    text = stringResource(R.string.filter_sets_retry),
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
        Box(modifier = Modifier.weight(1f)) { CatalogueContent(state, actions) }
    }
}

@Composable
private fun SearchBar(state: CatalogueUiState, actions: CatalogueActions) {
    val field = state.query.field
    SearchPill(
        value = state.query.text,
        onValueChange = actions.onTextChange,
        placeholder = stringResource(searchFieldHint(field)),
        tag = CatalogueTags.SEARCH,
        error = state.inputError?.let { searchErrorMessage(it) },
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
                options = SearchField.entries.map {
                    FilterOption(it, stringResource(searchFieldLabel(it)))
                },
                onSelect = { chosen -> chosen?.let(actions.onFieldChange) },
                tag = CatalogueTags.FIELD,
                modifier = Modifier.padding(end = 8.dp)
            )
        },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
}

@Composable
private fun CatalogueContent(state: CatalogueUiState, actions: CatalogueActions) {
    val failure = state.failure
    when {
        state.inputError != null -> Unit

        state.isLoading ->
            LoadingLine(stringResource(R.string.catalogue_loading), CatalogueTags.LOADING)

        state.cards.isEmpty() && failure != null -> FailureWithRetry(
            failure,
            actions.onRetry,
            CatalogueTags.ERROR,
            CatalogueTags.RETRY
        )

        state.cards.isEmpty() -> Column {
            InfoPanel(
                title = stringResource(R.string.catalogue_empty_title),
                message = stringResource(R.string.search_empty),
                tag = CatalogueTags.EMPTY
            )
            if (state.hasCriteria) ResetButton(actions.onReset)
        }

        else -> CardList(state, actions)
    }
}

@Composable
private fun ResetButton(onReset: () -> Unit) {
    OutlinedButton(
        onClick = onReset,
        modifier = Modifier.padding(horizontal = 16.dp).testTag(CatalogueTags.RESET)
    ) {
        Text(stringResource(R.string.search_reset))
    }
}

@Composable
private fun CardList(state: CatalogueUiState, actions: CatalogueActions) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(state.cards, key = { it.id }) { card ->
            CardLine(
                card = card,
                onClick = { actions.onOpenCard(card) },
                tag = CatalogueTags.card(card.id)
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        }
        item {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                state.failure?.let { ErrorBanner(stringResource(requestFailureMessage(it))) }
                if (state.hasMore) {
                    BusyButton(
                        text = stringResource(R.string.catalogue_more),
                        busyText = stringResource(R.string.catalogue_loading),
                        busy = state.isLoadingMore,
                        onClick = actions.onLoadMore,
                        modifier = Modifier.padding(top = 8.dp).testTag(CatalogueTags.MORE)
                    )
                }
            }
        }
    }
}

private val previewCards = listOf(
    CatalogCard(
        "sv3pt5-133",
        "Eevee",
        "133/165",
        "151",
        CardCategory.POKEMON,
        "Common",
        Finish.entries,
        false
    ),
    CatalogCard(
        "sv8pt5-34",
        "Espeon",
        "034/131",
        "Prismatic Evolutions",
        CardCategory.POKEMON,
        "Rare",
        Finish.entries,
        false
    )
)

@Preview(showBackground = true)
@Composable
private fun CatalogueScreenPreview() {
    PokeLedgerTheme {
        CatalogueScreen(
            state = CatalogueUiState(cards = previewCards, isLoading = false),
            actions = CatalogueActions()
        )
    }
}
