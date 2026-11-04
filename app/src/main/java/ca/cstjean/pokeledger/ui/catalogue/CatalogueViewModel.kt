package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class CatalogueListState<T>(
    val items: List<T> = emptyList(),
    val nextPage: Int? = 1,
    val loading: Boolean = false,
    val error: CatalogueError? = null
) {
    val requestPage: Int?
        get() = when {
            loading -> null
            nextPage != null -> nextPage
            items.isEmpty() -> 1
            else -> null
        }
}

data class CatalogueDetailState(
    val id: String? = null,
    val card: CatalogueCard? = null,
    val loading: Boolean = false,
    val error: CatalogueError? = null
)

data class CatalogueSearchFilters(
    val query: String = "",
    val rarity: CardRarity? = null,
    val finish: CardFinish? = null
) {
    val active: Boolean get() = query.isNotBlank() || rarity != null || finish != null
}

class CatalogueViewModel(private var repository: CatalogueRepository = MockCatalogueRepository()) :
    ViewModel() {
    var extensions by mutableStateOf(CatalogueListState<CatalogueExtension>())
        private set
    var cards by mutableStateOf(CatalogueListState<CatalogueCard>())
        private set
    var detail by mutableStateOf(CatalogueDetailState())
        private set
    var selectedExtension by mutableStateOf<CatalogueExtension?>(null)
        private set
    var category by mutableStateOf<CardCategory?>(null)
        private set
    var scenario by mutableStateOf(MockScenario.Success)
        private set
    var filters by mutableStateOf(CatalogueSearchFilters())
        private set
    private var cardsJob: Job? = null
    private var detailJob: Job? = null
    private var extensionsJob: Job? = null

    init {
        loadExtensions()
    }

    fun loadExtensions() {
        val page = extensions.requestPage ?: if (extensions.error != null) 1 else return
        extensions = extensions.copy(loading = true, error = null)
        extensionsJob = viewModelScope.launch {
            when (val response = repository.extensions(page)) {
                is CatalogueResponse.Failure ->
                    extensions =
                        extensions.copy(loading = false, error = response.error)

                is CatalogueResponse.Success -> {
                    val result = response.value
                    val previous = if (page == 1) emptyList() else extensions.items
                    extensions =
                        if (result.isValid(page, previous.map { it.id }) { it.id }) {
                            CatalogueListState(previous + result.items, result.nextPage)
                        } else {
                            extensions.copy(loading = false, error = CatalogueError.InvalidResponse)
                        }
                }
            }
        }
    }

    fun openExtension(extension: CatalogueExtension) {
        if (!extension.supported) {
            extensions = extensions.copy(error = CatalogueError.Forbidden)
            return
        }
        cardsJob?.cancel()
        if (selectedExtension?.id != extension.id) filters = CatalogueSearchFilters()
        selectedExtension = extension
        category = null
        cards = CatalogueListState()
        loadCards()
    }

    fun selectCategory(selected: CardCategory?) {
        cardsJob?.cancel()
        category = selected
        cards = CatalogueListState()
        loadCards()
    }

    fun updateFilters(selected: CatalogueSearchFilters) {
        filters = selected
    }

    fun loadCards() {
        val extension = selectedExtension ?: return
        val page = cards.requestPage ?: return
        cards = cards.copy(loading = true, error = null)
        cardsJob = viewModelScope.launch {
            when (val response = repository.cards(extension.id, category, page)) {
                is CatalogueResponse.Failure ->
                    cards =
                        cards.copy(loading = false, error = response.error)

                is CatalogueResponse.Success -> {
                    val result = response.value
                    val valid = result.isValid(page, cards.items.map { it.id }) { it.id } &&
                        result.items.all {
                            it.extensionId == extension.id &&
                                (category == null || it.category == category)
                        }
                    cards = if (valid) {
                        CatalogueListState(cards.items + result.items, result.nextPage)
                    } else {
                        cards.copy(loading = false, error = CatalogueError.InvalidResponse)
                    }
                }
            }
        }
    }

    fun openCard(id: String) {
        detailJob?.cancel()
        detail = CatalogueDetailState(id = id, loading = true)
        detailJob = viewModelScope.launch {
            detail = when (val response = repository.card(id)) {
                is CatalogueResponse.Failure -> CatalogueDetailState(
                    id = id,
                    error = response.error
                )

                is CatalogueResponse.Success -> if (response.value.id == id) {
                    CatalogueDetailState(id = id, card = response.value)
                } else {
                    CatalogueDetailState(id = id, error = CatalogueError.InvalidResponse)
                }
            }
        }
    }

    fun back() {
        if (detail.id != null) {
            detailJob?.cancel()
            detail = CatalogueDetailState()
        } else {
            cardsJob?.cancel()
            selectedExtension = null
            cards = CatalogueListState()
        }
    }

    fun selectScenario(selected: MockScenario) {
        extensionsJob?.cancel()
        cardsJob?.cancel()
        detailJob?.cancel()
        scenario = selected
        repository = MockCatalogueRepository(selected)
        selectedExtension = null
        category = null
        filters = CatalogueSearchFilters()
        detail = CatalogueDetailState()
        cards = CatalogueListState()
        extensions = CatalogueListState()
        loadExtensions()
    }
}
