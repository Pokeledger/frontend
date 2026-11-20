package ca.cstjean.pokeledger.ui.catalogue

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.PokemonResult
import ca.cstjean.pokeledger.domain.catalog.PokemonSpecies
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SearchInputError
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.catalog.SetSort
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.ui.common.clearAll
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State of the catalogue: the criteria, the pages loaded, the extensions and the Pokémon of the filters.
 * Loading ([isLoading]), error ([failure] without [cards]) and no result are distinct.
 */
data class CatalogueUiState(
    val query: CardQuery = CardQuery(),
    val inputError: SearchInputError? = null,
    val cards: List<CatalogCard> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val failure: RequestFailure? = null,
    val page: Int = 0,
    val hasMore: Boolean = false,
    val sets: List<CardSet> = emptyList(),
    val setsFailure: RequestFailure? = null,
    /** The extensions are being read: the first screen of the catalogue waits for them. */
    val setsLoading: Boolean = false,
    val pokemon: List<PokemonSpecies> = emptyList(),
    val pokemonFailure: RequestFailure? = null,
    val pokemonLoading: Boolean = false,
    /** Order of the extensions: most recent first by default. */
    val setSort: SetSort = SetSort.RECENT
) {
    val hasCriteria: Boolean get() = query.trimmed.isNotEmpty() || query.hasFilter

    /**
     * The catalogue opens on its extensions: without a text, an extension or a filter, the
     * extensions are listed instead of the cards. Choosing one lists its cards; a text or a filter searches
     * the whole catalogue.
     */
    val showsSets: Boolean get() = !hasCriteria

    /** The extension whose cards are listed, if any. */
    val openSet: CardSet? get() = query.setId?.let { id -> sets.firstOrNull { it.id == id } }
}

/**
 * The catalogue: first the extensions, then the cards of the one
 * chosen, or of the whole catalog for a search, page by page, searched and filtered by the server. Every
 * change of criteria starts again from page 1; an answer is only applied if no newer search started since
 * its request. The criteria survive the recreation of the activity.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // One function per criterion the user can change.
class CatalogueViewModel @Inject constructor(
    private val repository: CatalogRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {
    override fun onCleared() = savedStateHandle.clearAll()

    private val mutableState = MutableStateFlow(CatalogueUiState(query = restoredQuery()))
    val state: StateFlow<CatalogueUiState> = mutableState.asStateFlow()

    private var searchJob: Job? = null
    private var setsJob: Job? = null

    // Incremented by each search: an older answer never replaces a newer search.
    private var generation = 0

    init {
        loadSets()
        search(debounce = false)
    }

    fun onTextChange(value: String) = change(debounce = true) { copy(text = value) }

    fun onFieldChange(field: SearchField) = change { copy(field = field) }

    fun onSetChange(setId: String?) = change { copy(setId = setId) }

    fun onRarityChange(rarity: String?) = change { copy(rarity = rarity) }

    fun onFinishChange(finish: Finish?) = change { copy(finish = finish) }

    fun onCategoryChange(category: CardCategory?) = change { copy(category = category) }

    fun onPokemonChange(pokemon: Int?) = change { copy(pokemon = pokemon) }

    /** Lists the cards of an extension chosen in the list of extensions. */
    fun openSet(setId: String) = change { copy(setId = setId) }

    /** Clears the text and every filter: the list of extensions again. */
    fun reset() = change { CardQuery() }

    fun retry() = search(debounce = false)

    fun retrySets() = loadSets()

    fun onSetSortChange(sort: SetSort) {
        if (sort == mutableState.value.setSort) return
        mutableState.update { it.copy(setSort = sort) }
        loadSets()
    }

    fun retryPokemon() = loadPokemon()

    private fun change(debounce: Boolean = false, edit: CardQuery.() -> CardQuery) {
        val current = mutableState.value.query
        val query = current.edit()
        if (query == current) return
        save(query)
        mutableState.update { it.copy(query = query) }
        search(debounce)
    }

    // The three outcomes of a change: the extensions, an invalid text, or a search.
    @Suppress("LongMethod")
    private fun search(debounce: Boolean) {
        searchJob?.cancel()
        val query = mutableState.value.query
        val error = query.validate()
        val ticket = ++generation
        if (error == null && mutableState.value.showsSets) {
            // The list of extensions: no card is asked for.
            mutableState.update {
                it.copy(
                    inputError = null,
                    cards = emptyList(),
                    page = 0,
                    hasMore = false,
                    isLoading = false,
                    isLoadingMore = false,
                    failure = null
                )
            }
            return
        }
        if (error != null) {
            // An invalid text sends nothing: the message is shown under the field.
            mutableState.update {
                it.copy(
                    inputError = error,
                    cards = emptyList(),
                    page = 0,
                    hasMore = false,
                    isLoading = false,
                    isLoadingMore = false,
                    failure = null
                )
            }
            return
        }
        mutableState.update {
            it.copy(
                inputError = null,
                hasMore = false,
                isLoading = true,
                isLoadingMore = false,
                failure = null
            )
        }
        searchJob = viewModelScope.launch {
            if (debounce) delay(DEBOUNCE_MILLIS)
            val result = repository.browse(query, FIRST_PAGE)
            if (ticket != generation) return@launch
            mutableState.update { it.withPage(result, append = false) }
        }
    }

    fun loadMore() {
        val current = mutableState.value
        if (!current.hasMore || current.isLoading || current.isLoadingMore) return
        val ticket = generation
        mutableState.update { it.copy(isLoadingMore = true, failure = null) }
        searchJob = viewModelScope.launch {
            val result = repository.browse(current.query, current.page + 1)
            if (ticket != generation) return@launch
            mutableState.update { it.withPage(result, append = true) }
        }
    }

    private fun CatalogueUiState.withPage(result: SearchResult, append: Boolean) = when (result) {
        is SearchResult.Success -> copy(
            cards = if (append) cards + result.cards.items else result.cards.items,
            isLoading = false,
            isLoadingMore = false,
            page = result.cards.page,
            hasMore = result.cards.hasMore
        )

        // A failed next page keeps the pages already shown.
        is SearchResult.Failed -> copy(
            isLoading = false,
            isLoadingMore = false,
            failure = result.failure
        )
    }

    private fun loadSets() {
        // Only the last order asked is shown: an older answer never replaces it.
        setsJob?.cancel()
        mutableState.update { it.copy(setsFailure = null, setsLoading = true) }
        setsJob = viewModelScope.launch {
            when (val result = repository.sets(mutableState.value.setSort)) {
                is SetsResult.Success -> mutableState.update {
                    it.copy(sets = result.sets, setsLoading = false)
                }

                is SetsResult.Failed -> mutableState.update {
                    it.copy(setsFailure = result.failure, setsLoading = false)
                }
            }
        }
    }

    private fun loadPokemon() {
        mutableState.update { it.copy(pokemonFailure = null, pokemonLoading = true) }
        viewModelScope.launch {
            when (val result = repository.pokemon()) {
                is PokemonResult.Success ->
                    mutableState.update {
                        it.copy(pokemon = result.pokemon, pokemonLoading = false)
                    }

                is PokemonResult.Failed -> mutableState.update {
                    it.copy(pokemonFailure = result.failure, pokemonLoading = false)
                }
            }
        }
    }

    private fun save(query: CardQuery) {
        savedStateHandle[KEY_TEXT] = query.text
        savedStateHandle[KEY_FIELD] = query.field.name
        savedStateHandle[KEY_SET] = query.setId
        savedStateHandle[KEY_RARITY] = query.rarity
        savedStateHandle[KEY_FINISH] = query.finish?.name
        savedStateHandle[KEY_CATEGORY] = query.category?.name
        savedStateHandle[KEY_POKEMON] = query.pokemon
    }

    private fun restoredQuery() = CardQuery(
        text = savedStateHandle[KEY_TEXT] ?: "",
        field = savedStateHandle.get<String>(KEY_FIELD)
            ?.let { name -> SearchField.entries.firstOrNull { it.name == name } }
            ?: SearchField.NAME,
        setId = savedStateHandle[KEY_SET],
        rarity = savedStateHandle[KEY_RARITY],
        finish = savedStateHandle.get<String>(KEY_FINISH)
            ?.let { name -> Finish.entries.firstOrNull { it.name == name } },
        category = savedStateHandle.get<String>(KEY_CATEGORY)
            ?.let { name -> CardCategory.entries.firstOrNull { it.name == name } },
        pokemon = savedStateHandle[KEY_POKEMON]
    )

    private companion object {
        const val FIRST_PAGE = 1
        const val DEBOUNCE_MILLIS = 300L
        const val KEY_TEXT = "catalogue_text"
        const val KEY_FIELD = "catalogue_field"
        const val KEY_SET = "catalogue_set"
        const val KEY_RARITY = "catalogue_rarity"
        const val KEY_FINISH = "catalogue_finish"
        const val KEY_CATEGORY = "catalogue_category"
        const val KEY_POKEMON = "catalogue_pokemon"
    }
}
