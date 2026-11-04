package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Server-side catalogue search (P2A26E1-16). Every criterion change restarts the pagination; a
 * response is applied only if no newer search started since its request.
 */
class CatalogueSearchViewModel(
    private var repository: CatalogueRepository = MockCatalogueRepository()
) : ViewModel() {
    var query by mutableStateOf(CatalogueSearchQuery())
        private set
    var inputError by mutableStateOf<CatalogueSearchInputError?>(null)
        private set

    /** Criteria of the results on screen; null when no search is running. */
    var submitted by mutableStateOf<CatalogueSearchQuery?>(null)
        private set
    var results by mutableStateOf(CatalogueListState<CatalogueCard>(nextPage = null))
        private set
    var extensionOptions by mutableStateOf(CatalogueListState<CatalogueExtension>())
        private set
    private var scenario = MockScenario.Success
    private var searchJob: Job? = null
    private var optionsJob: Job? = null
    private var generation = 0

    init {
        loadExtensionOptions()
    }

    /** True when the screen shows search results rather than the extensions. */
    val active: Boolean get() = !query.isBlank

    fun updateText(text: String) = search(query.copy(text = text), debounce = true)

    fun selectField(field: CatalogueSearchField) = search(query.copy(field = field))

    fun selectExtension(extensionId: String?) = search(query.copy(extensionId = extensionId))

    fun selectCategory(category: CardCategory?) = search(query.copy(category = category))

    fun reset() = search(CatalogueSearchQuery())

    fun loadExtensionOptions() {
        if (extensionOptions.loading) return
        val source = repository
        extensionOptions = extensionOptions.copy(loading = true, error = null)
        optionsJob = viewModelScope.launch {
            val response = source.extensionOptions()
            if (source !== repository) return@launch
            extensionOptions = when (response) {
                is CatalogueResponse.Failure ->
                    extensionOptions.copy(loading = false, error = response.error)

                is CatalogueResponse.Success -> {
                    val items = response.value
                    if (CataloguePage(items, null).isValid(1, emptyList()) { it.id } &&
                        items.all { it.supported }
                    ) {
                        CatalogueListState(items, nextPage = null)
                    } else {
                        extensionOptions.copy(
                            loading = false,
                            error = CatalogueError.InvalidResponse
                        )
                    }
                }
            }
        }
    }

    /** Loads the next page, or retries the page that failed. */
    fun loadMore() {
        val criteria = submitted ?: return
        val page = results.requestPage ?: return
        results = results.copy(loading = true, error = null)
        searchJob = viewModelScope.launch { fetch(criteria, page, generation) }
    }

    /** Mock only: the search follows the scenario chosen in the catalogue. */
    fun useScenario(selected: MockScenario) {
        if (selected == scenario) return
        optionsJob?.cancel()
        scenario = selected
        repository = MockCatalogueRepository(selected)
        extensionOptions = CatalogueListState()
        loadExtensionOptions()
        reset()
    }

    private fun search(criteria: CatalogueSearchQuery, debounce: Boolean = false) {
        searchJob?.cancel()
        val token = ++generation
        query = criteria
        inputError = criteria.validate()
        if (inputError != null || criteria.isBlank) {
            submitted = null
            results = CatalogueListState(nextPage = null)
            return
        }
        submitted = criteria
        results = CatalogueListState(loading = true)
        searchJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MILLIS)
            fetch(criteria, 1, token)
        }
    }

    private suspend fun fetch(criteria: CatalogueSearchQuery, page: Int, token: Int) {
        val response = repository.search(criteria, page)
        if (token != generation) return
        results = when (response) {
            is CatalogueResponse.Failure -> results.copy(loading = false, error = response.error)

            is CatalogueResponse.Success -> {
                val result = response.value
                val valid = result.isValid(page, results.items.map { it.id }) { it.id } &&
                    result.items.all {
                        (criteria.extensionId == null || it.extensionId == criteria.extensionId) &&
                            (criteria.category == null || it.category == criteria.category)
                    }
                if (valid) {
                    CatalogueListState(results.items + result.items, result.nextPage)
                } else {
                    results.copy(loading = false, error = CatalogueError.InvalidResponse)
                }
            }
        }
    }
}

private const val SEARCH_DEBOUNCE_MILLIS = 300L
