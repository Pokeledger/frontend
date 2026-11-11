@file:Suppress("TooManyFunctions") // The catalogue: its extensions, its cards and their states.

package ca.cstjean.pokeledger.ui.catalogue

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CardSet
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
    const val SETS = "catalogue_sets"
    const val SETS_LOADING = "catalogue_sets_loading"
    const val SETS_EMPTY = "catalogue_sets_empty"
    const val SETS_ERROR = "catalogue_sets_error"
    const val ALL_SETS = "catalogue_all_sets"
    const val HEADER = "catalogue_header"
    const val POKEMON_RETRY = "catalogue_pokemon_retry"

    fun card(id: String) = "catalogue_card_$id"

    fun set(id: String) = "catalogue_set_$id"
}

/** Callbacks of [CatalogueScreen], grouped so the screen stays independent from the ViewModel. */
data class CatalogueActions(
    val onTextChange: (String) -> Unit = {},
    val onFieldChange: (SearchField) -> Unit = {},
    val onSetChange: (String?) -> Unit = {},
    val onRarityChange: (String?) -> Unit = {},
    val onFinishChange: (Finish?) -> Unit = {},
    val onCategoryChange: (CardCategory?) -> Unit = {},
    val onPokemonChange: (Int?) -> Unit = {},
    val onOpenSet: (String) -> Unit = {},
    val onReset: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRetrySets: () -> Unit = {},
    val onRetryPokemon: () -> Unit = {},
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
            onPokemonChange = viewModel::onPokemonChange,
            onOpenSet = viewModel::openSet,
            onReset = viewModel::reset,
            onRetry = viewModel::retry,
            onRetrySets = viewModel::retrySets,
            onRetryPokemon = viewModel::retryPokemon,
            onLoadMore = viewModel::loadMore,
            onOpenCard = onOpenCard
        )
    )
}

/**
 * The catalogue of the Évoli mock-up (P2A26E1-147): it opens on the extensions, to reach a set quickly; one
 * of them lists its cards, page by page. The search and the filters stay above, and search the whole
 * catalogue. « Toutes les extensions » (or back) returns to the extensions.
 */
@Composable
fun CatalogueScreen(
    state: CatalogueUiState,
    actions: CatalogueActions,
    modifier: Modifier = Modifier
) {
    // Back from the cards returns to the extensions, before leaving the tab.
    BackHandler(enabled = !state.showsSets, onBack = actions.onReset)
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
                category = state.query.category,
                pokemon = state.pokemon,
                pokemonNumber = state.query.pokemon
            ),
            actions = CardFilterActions(
                // The list of extensions is the choice of the extension: no chip for it there.
                onSet = actions.onSetChange.takeUnless { state.showsSets },
                onRarity = actions.onRarityChange,
                onFinish = actions.onFinishChange,
                onCategory = actions.onCategoryChange,
                onPokemon = actions.onPokemonChange
            ),
            modifier = Modifier.padding(top = 8.dp)
        )
        RetryLinks(state, actions)
        Box(modifier = Modifier.weight(1f)) {
            if (state.showsSets) {
                SetList(state, actions)
            } else {
                Column {
                    CardsHeader(state, actions.onReset)
                    Box(modifier = Modifier.weight(1f)) { CatalogueContent(state, actions) }
                }
            }
        }
    }
}

// The extensions or the Pokémon of the filters could not be read: a link reads them again.
@Composable
private fun RetryLinks(state: CatalogueUiState, actions: CatalogueActions) {
    if (state.setsFailure != null && !state.showsSets) {
        RetryLink(R.string.filter_sets_retry, actions.onRetrySets, CatalogueTags.SETS_RETRY)
    }
    if (state.pokemonFailure != null) {
        RetryLink(
            R.string.filter_pokemon_retry,
            actions.onRetryPokemon,
            CatalogueTags.POKEMON_RETRY
        )
    }
}

@Composable
private fun RetryLink(@StringRes text: Int, onClick: () -> Unit, tag: String) {
    TextButton(onClick = onClick, modifier = Modifier.padding(horizontal = 8.dp).testTag(tag)) {
        Text(text = stringResource(text), color = MaterialTheme.colorScheme.secondary)
    }
}

/** « ‹ Toutes les extensions », then what is listed: the extension chosen, or the whole catalogue. */
@Composable
private fun CardsHeader(state: CatalogueUiState, onShowSets: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        TextButton(onClick = onShowSets, modifier = Modifier.testTag(CatalogueTags.ALL_SETS)) {
            Text(
                text = "‹ " + stringResource(R.string.catalogue_all_sets),
                color = MaterialTheme.colorScheme.secondary
            )
        }
        Text(
            text = when {
                state.openSet != null -> checkNotNull(state.openSet).name

                // The extensions could not be read: no raw identifier, the word « Extension ».
                state.query.setId != null -> stringResource(R.string.filter_extension)

                else -> stringResource(R.string.catalogue_search_everywhere)
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .semantics { heading() }
                .testTag(CatalogueTags.HEADER)
        )
    }
}

/** The first screen of the catalogue: its extensions; one that is not supported cannot be opened. */
@Composable
private fun SetList(state: CatalogueUiState, actions: CatalogueActions) {
    val failure = state.setsFailure
    when {
        state.setsLoading && state.sets.isEmpty() ->
            LoadingLine(stringResource(R.string.catalogue_sets_loading), CatalogueTags.SETS_LOADING)

        failure != null && state.sets.isEmpty() -> FailureWithRetry(
            failure,
            actions.onRetrySets,
            CatalogueTags.SETS_ERROR,
            CatalogueTags.SETS_RETRY
        )

        state.sets.isEmpty() -> InfoPanel(
            title = stringResource(R.string.catalogue_sets_title),
            message = stringResource(R.string.catalogue_sets_empty),
            tag = CatalogueTags.SETS_EMPTY
        )

        else -> LazyColumn(modifier = Modifier.fillMaxSize().testTag(CatalogueTags.SETS)) {
            item {
                Text(
                    text = stringResource(R.string.catalogue_sets_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            items(state.sets, key = { it.id }) { set ->
                SetLine(set, onOpen = { actions.onOpenSet(set.id) })
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }
        }
    }
}

@Composable
private fun SetLine(set: CardSet, onOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = set.supported, role = Role.Button, onClick = onOpen)
            .testTag(CatalogueTags.set(set.id))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = set.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (set.supported) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            if (!set.supported) {
                Text(
                    text = stringResource(R.string.catalogue_sets_unsupported),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (set.supported) {
            Text(text = "›", style = MaterialTheme.typography.titleLarge)
        }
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
            state = CatalogueUiState(
                query = CardQuery(setId = "sv3pt5"),
                cards = previewCards,
                isLoading = false,
                sets = listOf(CardSet("sv3pt5", "151"))
            ),
            actions = CatalogueActions()
        )
    }
}
