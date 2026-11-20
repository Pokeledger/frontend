@file:Suppress("TooManyFunctions") // The catalogue: its extensions, its cards and their states.

package ca.cstjean.pokeledger.ui.catalogue

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import ca.cstjean.pokeledger.domain.catalog.SetSort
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
import ca.cstjean.pokeledger.ui.common.PillLabel
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.ScrollToTopButton
import ca.cstjean.pokeledger.ui.common.SearchPill
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.SetSearchPanel
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import ca.cstjean.pokeledger.ui.common.searchErrorMessage
import ca.cstjean.pokeledger.ui.common.searchFieldHint
import ca.cstjean.pokeledger.ui.common.searchFieldLabel
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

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
    const val LIST = "catalogue_list"
    const val TOP = "catalogue_top"
    const val HEADER = "catalogue_header"
    const val POKEMON_RETRY = "catalogue_pokemon_retry"

    fun card(id: String) = "catalogue_card_$id"

    fun set(id: String) = "catalogue_set_$id"
}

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
    val onSetSortChange: (SetSort) -> Unit = {},
    val onRetryPokemon: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onOpenCard: (CatalogCard) -> Unit = {}
)

@Composable
fun CatalogueRoute(
    viewModel: CatalogueViewModel,
    onOpenCard: (CatalogCard) -> Unit,
    title: String = stringResource(R.string.catalogue_title),
    titleAction: (@Composable () -> Unit)? = null,
    cardBadge: (CatalogCard) -> String? = { null }
) {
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
            onSetSortChange = viewModel::onSetSortChange,
            onRetryPokemon = viewModel::retryPokemon,
            onLoadMore = viewModel::loadMore,
            onOpenCard = onOpenCard
        ),
        title = title,
        titleAction = titleAction,
        cardBadge = cardBadge
    )
}

/**
 * The catalogue of the Évoli mock-up: it opens on the extensions, to reach a set quickly; one
 * of them lists its cards, page by page. The search and the filters are the first items of the list:
 * they scroll away with it, and « Remonter en haut » brings them back. They search the whole
 * catalogue. The system back returns from the cards to the extensions.
 */
@Composable
@Suppress("LongParameterList") // The state, its actions, and how « Ajouter des cartes » dresses it.
fun CatalogueScreen(
    state: CatalogueUiState,
    actions: CatalogueActions,
    modifier: Modifier = Modifier,
    /** The title: « Catalogue », or « Ajouter des cartes » when it adds cards to a goal. */
    title: String = stringResource(R.string.catalogue_title),
    /** An action at the right of the title (« Terminer » of « Ajouter des cartes »), or none. */
    titleAction: (@Composable () -> Unit)? = null,
    /** A badge beside a card (« Dans l'objectif »), or null. */
    cardBadge: (CatalogCard) -> String? = { null }
) {
    var choosingSet by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !state.showsSets && !choosingSet, onBack = actions.onReset)
    BackHandler(enabled = choosingSet) { choosingSet = false }
    val listState = rememberLazyListState()
    LaunchedEffect(state.showsSets) { listState.scrollToItem(0) }
    Column(modifier = modifier.fillMaxSize()) {
        if (choosingSet) {
            SetPickerTitle {
                choosingSet = false
            }
        } else {
            // An extension open: « ‹ » goes back to all the extensions, like Android's back.
            ScreenTitle(
                title,
                onBack = actions.onReset.takeIf { !state.showsSets },
                action = titleAction
            )
        }
        Box(Modifier.weight(1f)) {
            if (choosingSet) {
                CatalogueSetPicker(state, actions) { choosingSet = false }
            } else {
                CatalogueList(state, actions, listState, { choosingSet = true }, cardBadge)
            }
        }
    }
}

@Composable
private fun SetPickerTitle(onClose: () -> Unit) {
    ScreenTitle(stringResource(R.string.catalogue_sets_title), action = {
        SecondaryPill(
            onClick = onClose,
            modifier = Modifier.testTag("catalogue_set_picker_close")
        ) {
            Text(stringResource(R.string.action_close), color = MaterialTheme.colorScheme.onSurface)
        }
    })
}

@Composable
private fun CatalogueSetPicker(
    state: CatalogueUiState,
    actions: CatalogueActions,
    onClose: () -> Unit
) {
    SetSearchPanel(
        sets = state.sets,
        ready = !state.setsLoading && state.setsFailure == null,
        selected = state.query.setId,
        status = {
            if (state.setsLoading) {
                LoadingLine(
                    stringResource(R.string.catalogue_sets_loading),
                    CatalogueTags.SETS_LOADING
                )
            }
            state.setsFailure?.let {
                FailureWithRetry(
                    it,
                    actions.onRetrySets,
                    CatalogueTags.SETS_ERROR,
                    CatalogueTags.SETS_RETRY
                )
            }
        }
    ) {
        onClose()
        actions.onSetChange(it)
    }
}

@Composable
private fun CatalogueList(
    state: CatalogueUiState,
    actions: CatalogueActions,
    listState: LazyListState,
    onChooseSet: () -> Unit,
    cardBadge: (CatalogCard) -> String?
) {
    val pastHeader by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = LIST_BOTTOM),
            modifier = Modifier.fillMaxSize()
                .testTag(if (state.showsSets) CatalogueTags.SETS else CatalogueTags.LIST)
        ) {
            item(key = "header") { Controls(state, actions, onChooseSet) }
            if (state.showsSets) {
                setList(state, actions)
            } else {
                item(key = "cards-header") { CardsHeader(state) }
                catalogueContent(state, actions, cardBadge)
            }
        }
        ScrollToTopButton(
            visible = pastHeader,
            onScrollToTop = { listState.animateScrollToItem(0) },
            tag = CatalogueTags.TOP
        )
    }
}

// The search, the filters and the links to read them again: the first item of the list.
@Composable
private fun Controls(state: CatalogueUiState, actions: CatalogueActions, onChooseSet: () -> Unit) {
    Column {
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
                pokemonNumber = state.query.pokemon,
                setsReady = !state.setsLoading && state.setsFailure == null,
                secretOption = true
            ),
            actions = CardFilterActions(
                // Searchable choice stays available above the initial list too.
                onSet = actions.onSetChange,
                onRarity = actions.onRarityChange,
                onFinish = actions.onFinishChange,
                onCategory = actions.onCategoryChange,
                onPokemon = actions.onPokemonChange,
                onOpenSetSearch = onChooseSet
            ),
            modifier = Modifier.padding(top = 8.dp),
            searchableSets = true
        )
        if ((!state.showsSets && state.setsLoading) || state.pokemonLoading) {
            LoadingLine(stringResource(R.string.catalogue_loading), "catalogue_filters_loading")
        }
        RetryLinks(state, actions)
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
    SecondaryPill(onClick = onClick, modifier = Modifier.padding(horizontal = 8.dp).testTag(tag)) {
        PillLabel(stringResource(text))
    }
}

/** What is listed: the extension chosen, or the whole catalogue. The system back returns to the extensions. */
@Composable
private fun CardsHeader(state: CatalogueUiState) {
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
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { heading() }
            .testTag(CatalogueTags.HEADER)
    )
}

/** The first screen of the catalogue: its extensions; one that is not supported cannot be opened. */
private fun LazyListScope.setList(state: CatalogueUiState, actions: CatalogueActions) {
    val failure = state.setsFailure
    when {
        state.setsLoading && state.sets.isEmpty() -> item(key = "sets-loading") {
            LoadingLine(stringResource(R.string.catalogue_sets_loading), CatalogueTags.SETS_LOADING)
        }

        failure != null && state.sets.isEmpty() -> item(key = "sets-failure") {
            FailureWithRetry(
                failure,
                actions.onRetrySets,
                CatalogueTags.SETS_ERROR,
                CatalogueTags.SETS_RETRY
            )
        }

        state.sets.isEmpty() -> item(key = "sets-empty") {
            InfoPanel(
                title = stringResource(R.string.catalogue_sets_title),
                message = stringResource(R.string.catalogue_sets_empty),
                tag = CatalogueTags.SETS_EMPTY
            )
        }

        else -> {
            if (state.setsLoading) {
                item(key = "sets-refreshing") {
                    LoadingLine(
                        stringResource(R.string.catalogue_sets_loading),
                        CatalogueTags.SETS_LOADING
                    )
                }
            }
            if (failure != null) {
                item(key = "sets-failure") {
                    FailureWithRetry(
                        failure,
                        actions.onRetrySets,
                        CatalogueTags.SETS_ERROR,
                        CatalogueTags.SETS_RETRY
                    )
                }
            }
            item(key = "sets-hint") {
                Text(
                    text = stringResource(R.string.catalogue_sets_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            item(key = "sets-sort") { SetSortChoice(state.setSort, actions.onSetSortChange) }
            items(state.sets, key = { "set-${it.id}" }) { set ->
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
            Text(
                text = releaseLine(set),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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

private fun LazyListScope.catalogueContent(
    state: CatalogueUiState,
    actions: CatalogueActions,
    cardBadge: (CatalogCard) -> String?
) {
    val failure = state.failure
    if (state.isLoading && state.cards.isNotEmpty()) {
        item(key = "refreshing") {
            LoadingLine(stringResource(R.string.catalogue_loading), CatalogueTags.LOADING)
        }
    }
    when {
        state.inputError != null -> Unit

        state.isLoading && state.cards.isEmpty() -> item(key = "loading") {
            LoadingLine(stringResource(R.string.catalogue_loading), CatalogueTags.LOADING)
        }

        state.cards.isEmpty() && failure != null -> item(key = "failure") {
            FailureWithRetry(failure, actions.onRetry, CatalogueTags.ERROR, CatalogueTags.RETRY)
        }

        state.cards.isEmpty() -> item(key = "empty") {
            Column {
                InfoPanel(
                    title = stringResource(R.string.catalogue_empty_title),
                    message = stringResource(R.string.search_empty),
                    tag = CatalogueTags.EMPTY
                )
                if (state.hasCriteria) ResetButton(actions.onReset)
            }
        }

        else -> cardList(state, actions, cardBadge)
    }
}

@Composable
private fun ResetButton(onReset: () -> Unit) {
    SecondaryPill(
        onClick = onReset,
        modifier = Modifier.padding(horizontal = 16.dp).testTag(CatalogueTags.RESET)
    ) {
        Text(stringResource(R.string.search_reset))
    }
}

private fun LazyListScope.cardList(
    state: CatalogueUiState,
    actions: CatalogueActions,
    cardBadge: (CatalogCard) -> String?
) {
    items(state.cards, key = { "card-${it.id}" }) { card ->
        CardLine(
            card = card,
            onClick = { actions.onOpenCard(card) },
            tag = CatalogueTags.card(card.id),
            badge = cardBadge(card)
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    }
    item(key = "footer") {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            state.failure?.let {
                if (state.hasMore) {
                    ErrorBanner(stringResource(requestFailureMessage(it)))
                } else {
                    FailureWithRetry(it, actions.onRetry, CatalogueTags.ERROR, CatalogueTags.RETRY)
                }
            }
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

// Room under the last line, so « Remonter en haut » never hides it.
private val LIST_BOTTOM = 80.dp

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

/** Order of the extensions: most recent first by default, or by name. */
@Composable
private fun SetSortChoice(selected: SetSort, onChange: (SetSort) -> Unit) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SetSort.entries.forEach { sort ->
            FilterChip(
                selected = sort == selected,
                onClick = { onChange(sort) },
                label = {
                    Text(
                        stringResource(
                            if (sort == SetSort.RECENT) {
                                R.string.catalogue_sort_recent
                            } else {
                                R.string.catalogue_sort_name
                            }
                        )
                    )
                },
                modifier = Modifier.testTag("catalogue_set_sort_${sort.apiValue}")
            )
        }
    }
}

/** « Sortie le 22 sept. 2023 », or that the date is unknown: never a guessed date. */
@Composable
private fun releaseLine(set: CardSet): String = set.releaseDate?.let {
    stringResource(
        R.string.catalogue_set_released,
        it.format(
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        )
    )
} ?: stringResource(R.string.catalogue_set_date_unknown)
