package ca.cstjean.pokeledger.ui.catalogue

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.PokemonResult
import ca.cstjean.pokeledger.domain.catalog.PokemonSpecies
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SearchInputError
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.catalog.SetSort
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.addcard.card
import kotlin.reflect.KClass
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogueViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeCatalogRepository()
    private val saved = SavedStateHandle()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun page(vararg ids: String, page: Int = 1, total: Int = ids.size) =
        SearchResult.Success(PagedResult(ids.map { card(id = it) }, page, total))

    private fun viewModel() = CatalogueViewModel(repository, saved)

    @Test
    fun anOlderOrderOfTheExtensions_neverReplacesTheOneChosenLast() = runTest(dispatcher) {
        val answers = SetSort.entries.associateWith { CompletableDeferred<SetsResult>() }
        val slow = object : CatalogRepository by repository {
            override suspend fun sets(sort: SetSort) = answers.getValue(sort).await()
        }
        val viewModel = CatalogueViewModel(slow, saved)
        viewModel.onSetSortChange(SetSort.NAME)
        viewModel.onSetSortChange(SetSort.RECENT)
        advanceUntilIdle()

        answers.getValue(
            SetSort.RECENT
        ).complete(SetsResult.Success(listOf(CardSet("new", "Recent"))))
        answers.getValue(
            SetSort.NAME
        ).complete(SetsResult.Success(listOf(CardSet("old", "By name"))))
        advanceUntilIdle()

        assertEquals(SetSort.RECENT, viewModel.state.value.setSort)
        assertEquals(listOf("new"), viewModel.state.value.sets.map { it.id })
    }

    @Test
    fun endingTheViewModel_forgetsWhatItSaved() = runTest(dispatcher) {
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T =
                viewModel() as T
        }
        val viewModel = ViewModelProvider.create(
            store,
            factory
        )["catalogue", CatalogueViewModel::class]
        viewModel.onTextChange("Pikachu")
        assertTrue(saved.keys().isNotEmpty())

        store.clear()

        assertTrue(saved.keys().isEmpty())
    }

    /** The catalogue reopened on the cards of an extension (its criteria were saved). */
    private fun inSet(): CatalogueViewModel {
        saved["catalogue_set"] = "sv3pt5"
        return viewModel()
    }

    @Test
    fun atTheStart_theExtensionsAreListed_andNoCardIsAskedFor() = runTest(dispatcher) {
        val viewModel = viewModel()
        assertTrue(viewModel.state.value.setsLoading)
        advanceUntilIdle()

        assertTrue(repository.queries.isEmpty())
        assertTrue(viewModel.state.value.showsSets)
        assertFalse(viewModel.state.value.isLoading)
        assertFalse(viewModel.state.value.setsLoading)
        assertEquals(2, viewModel.state.value.sets.size)
        assertEquals(0, repository.pokemonCalls)

        viewModel.openSet("sv3pt5")
        advanceUntilIdle()

        assertEquals(CardQuery(setId = "sv3pt5") to 1, repository.queries.single())
        assertEquals("151", viewModel.state.value.openSet?.name)
        assertEquals(1, viewModel.state.value.cards.size)
    }

    @Test
    fun thePokemonFilter_searchesTheWholeCatalog_andItsFailureCanBeRetried() = runTest(dispatcher) {
        repository.pokemonResult = PokemonResult.Failed(RequestFailure.NETWORK)
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals(0, repository.pokemonCalls)
        viewModel.retryPokemon()
        advanceUntilIdle()
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.pokemonFailure)

        repository.pokemonResult = PokemonResult.Success(listOf(PokemonSpecies(133, "Eevee")))
        viewModel.retryPokemon()
        viewModel.onPokemonChange(133)
        advanceUntilIdle()

        assertNull(viewModel.state.value.pokemonFailure)
        assertEquals(CardQuery(pokemon = 133), repository.queries.single().first)
        assertFalse(viewModel.state.value.showsSets)
        assertEquals(133, viewModel().state.value.query.pokemon)
    }

    @Test
    fun theText_isSentAfterAPause_andTheFiltersAtOnce() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onTextChange("e")
        advanceTimeBy(100)
        viewModel.onTextChange("ee")
        advanceUntilIdle()
        viewModel.onSetChange("sv3pt5")
        viewModel.onRarityChange("Rare")
        viewModel.onFinishChange(Finish.HOLO)
        viewModel.onCategoryChange(CardCategory.POKEMON)
        advanceUntilIdle()

        assertEquals(
            CardQuery("ee", SearchField.NAME, "sv3pt5", "Rare", Finish.HOLO, CardCategory.POKEMON),
            repository.queries.last().first
        )
        assertEquals(2, repository.queries.size)
        assertTrue(repository.queries.all { it.second == 1 })
        assertTrue(viewModel.state.value.hasCriteria)
    }

    @Test
    fun anInvalidText_sendsNothing_andShowsItsError() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onFieldChange(SearchField.POKEDEX_NUMBER)
        advanceUntilIdle()
        viewModel.onTextChange("2000")
        advanceUntilIdle()

        assertEquals(SearchInputError.INVALID_POKEDEX_NUMBER, viewModel.state.value.inputError)
        assertTrue(repository.queries.isEmpty())
        viewModel.onTextChange("133")
        advanceUntilIdle()
        assertNull(viewModel.state.value.inputError)
        assertEquals(133, repository.queries.last().first.pokedexNumber)
    }

    @Test
    fun reset_clearsEveryCriterion() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onSetChange("sv3pt5")
        advanceUntilIdle()

        viewModel.reset()
        advanceUntilIdle()

        assertEquals(CardQuery(), viewModel.state.value.query)
        // Back to the extensions: no card is asked for.
        assertEquals(1, repository.queries.size)
        assertTrue(viewModel.state.value.showsSets)
        assertTrue(viewModel.state.value.cards.isEmpty())
    }

    @Test
    fun anOlderAnswer_neverReplacesANewerSearch() = runTest(dispatcher) {
        val viewModel = inSet()
        advanceUntilIdle()
        repository.holdSearch()
        viewModel.onSetChange("old")
        advanceUntilIdle()

        repository.searchResult = page("new")
        viewModel.onSetChange("other")
        repository.answerSearch(page("old"))
        advanceUntilIdle()

        assertEquals(listOf("new"), viewModel.state.value.cards.map { it.id })
    }

    @Test
    fun changingText_blocksPaginationUntilTheFirstPageArrives() = runTest(dispatcher) {
        repository.searchResult = page("old", total = 25)
        val viewModel = inSet()
        advanceUntilIdle()

        repository.holdSearch()
        viewModel.onTextChange("new")
        viewModel.loadMore()
        advanceUntilIdle()
        viewModel.loadMore()

        assertEquals(listOf(1, 1), repository.queries.map { it.second })
        assertEquals(listOf("old"), viewModel.state.value.cards.map { it.id })
        assertTrue(viewModel.state.value.isLoading)
        repository.answerSearch(page("new", total = 25))
        advanceUntilIdle()
        repository.searchResult = page("next", page = 2, total = 25)
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf("new", "next"), viewModel.state.value.cards.map { it.id })
    }

    @Test
    fun aFailedNewSearch_cannotContinueThePreviousPagination() = runTest(dispatcher) {
        repository.searchResult = page("old", total = 25)
        val viewModel = inSet()
        advanceUntilIdle()

        repository.searchResult = SearchResult.Failed(RequestFailure.NETWORK)
        viewModel.onSetChange("new")
        advanceUntilIdle()
        viewModel.loadMore()

        assertEquals(listOf(1, 1), repository.queries.map { it.second })
        assertFalse(viewModel.state.value.hasMore)
        assertEquals(listOf("old"), viewModel.state.value.cards.map { it.id })
    }

    @Test
    fun loadMore_appends_andAFailureKeepsThePages() = runTest(dispatcher) {
        repository.searchResult = page("a", total = 25)
        val viewModel = inSet()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.hasMore)

        repository.searchResult = page("b", page = 2, total = 25)
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(listOf("a", "b"), viewModel.state.value.cards.map { it.id })
        assertEquals(2, repository.queries.last().second)

        repository.searchResult = SearchResult.Failed(RequestFailure.SERVER)
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(RequestFailure.SERVER, viewModel.state.value.failure)
        assertEquals(2, viewModel.state.value.cards.size)
    }

    @Test
    fun loadMore_isIgnoredWithoutMorePages_orWhileLoading() = runTest(dispatcher) {
        val viewModel = inSet()
        viewModel.loadMore()
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(1, repository.queries.size)
    }

    @Test
    fun aNextPageOfAnOlderSearch_isDropped() = runTest(dispatcher) {
        repository.searchResult = page("a", total = 25)
        val viewModel = inSet()
        advanceUntilIdle()
        repository.holdSearch()
        viewModel.loadMore()
        advanceUntilIdle()

        repository.searchResult = page("z")
        viewModel.onRarityChange("Rare")
        repository.answerSearch(page("b", page = 2, total = 25))
        advanceUntilIdle()

        assertEquals(listOf("z"), viewModel.state.value.cards.map { it.id })
    }

    @Test
    fun failures_areDistinctFromNoResult_andCanBeRetried() = runTest(dispatcher) {
        repository.searchResult = SearchResult.Failed(RequestFailure.NETWORK)
        repository.setsResult = SetsResult.Failed(RequestFailure.NETWORK)
        val viewModel = inSet()
        advanceUntilIdle()
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.setsFailure)

        repository.searchResult = page()
        repository.setsResult = SetsResult.Success(emptyList())
        viewModel.retry()
        viewModel.retrySets()
        advanceUntilIdle()

        assertNull(viewModel.state.value.failure)
        assertNull(viewModel.state.value.setsFailure)
        assertTrue(viewModel.state.value.cards.isEmpty())
    }

    @Test
    fun theCriteria_surviveTheRecreationOfTheScreen() = runTest(dispatcher) {
        val first = viewModel()
        first.onFieldChange(SearchField.COLLECTOR_NUMBER)
        first.onTextChange("133/165")
        first.onSetChange("sv3pt5")
        first.onRarityChange("Common")
        first.onFinishChange(Finish.REVERSE)
        first.onCategoryChange(CardCategory.TRAINER)
        advanceUntilIdle()

        val restored = viewModel()

        assertEquals(first.state.value.query, restored.state.value.query)
    }
}
