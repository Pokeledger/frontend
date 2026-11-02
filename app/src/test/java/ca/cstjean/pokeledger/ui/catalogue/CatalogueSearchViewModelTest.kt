package ca.cstjean.pokeledger.ui.catalogue

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class CatalogueSearchViewModelTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun typing_isDebouncedThenShowsMatchingCards() = runTest {
        val repository = RecordingRepository()
        val model = CatalogueSearchViewModel(repository)
        assertFalse(model.active)
        model.updateText("Ee")
        model.updateText("Eev")
        assertTrue(model.active)
        assertTrue(model.results.loading)
        advanceTimeBy(SEARCH_DEBOUNCE - 1)
        runCurrent()
        assertTrue(repository.queries.isEmpty())
        advanceUntilIdle()
        assertEquals(listOf(CatalogueSearchQuery(text = "Eev")), repository.queries)
        assertEquals(listOf("Eevee", "Eevee"), model.results.items.map { it.name })
        assertNull(model.results.nextPage)
        assertEquals(CatalogueSearchQuery(text = "Eev"), model.submitted)
    }

    @Test
    fun criteriaChange_restartsPaginationAtFirstPage() = runTest {
        val model = CatalogueSearchViewModel()
        model.updateText("e")
        advanceUntilIdle()
        model.loadMore()
        advanceUntilIdle()
        assertEquals(6, model.results.items.size)
        model.selectCategory(CardCategory.Pokemon)
        assertTrue(model.results.items.isEmpty())
        assertTrue(model.results.loading)
        advanceUntilIdle()
        assertEquals(3, model.results.items.size)
        assertTrue(model.results.items.all { it.category == CardCategory.Pokemon })
        model.selectExtension("pre")
        advanceUntilIdle()
        assertEquals(listOf("Espeon", "Umbreon"), model.results.items.map { it.name })
        model.selectField(CatalogueSearchField.CollectionNumber)
        model.updateText("60")
        advanceUntilIdle()
        assertEquals(listOf("Umbreon"), model.results.items.map { it.name })
    }

    @Test
    fun olderResponse_neverReplacesANewerSearch() = runTest {
        val repository = RecordingRepository(suspended = true)
        val model = CatalogueSearchViewModel(repository)
        model.selectCategory(CardCategory.Pokemon)
        runCurrent()
        model.selectCategory(CardCategory.Promo)
        runCurrent()
        assertEquals(2, repository.pending.size)
        repository.complete(1)
        advanceUntilIdle()
        assertEquals(listOf("mock-promo-eevee"), model.results.items.map { it.id })
        repository.complete(0)
        advanceUntilIdle()
        assertEquals(listOf("mock-promo-eevee"), model.results.items.map { it.id })
        assertEquals(CardCategory.Promo, model.submitted?.category)
    }

    @Test
    fun loadMoreResponse_isIgnoredAfterCriteriaChange() = runTest {
        val repository = RecordingRepository(suspended = true)
        val model = CatalogueSearchViewModel(repository)
        model.selectCategory(CardCategory.Pokemon)
        runCurrent()
        repository.complete(0)
        advanceUntilIdle()
        model.loadMore()
        runCurrent()
        model.reset()
        repository.complete(1)
        advanceUntilIdle()
        assertFalse(model.active)
        assertTrue(model.results.items.isEmpty())
        assertFalse(model.results.loading)
    }

    @Test
    fun noResultAndNetworkFailure_areDistinctAndRecoverable() = runTest {
        val model = CatalogueSearchViewModel(MockCatalogueRepository(MockScenario.Offline))
        model.selectField(CatalogueSearchField.PokedexNumber)
        model.updateText("25")
        advanceUntilIdle()
        assertEquals(CatalogueError.Offline, model.results.error)
        model.loadMore()
        advanceUntilIdle()
        assertNull(model.results.error)
        assertTrue(model.results.items.isEmpty())
        assertNull(model.results.nextPage)
        model.updateText("133")
        advanceUntilIdle()
        assertEquals(CatalogueError.Offline, model.results.error)
        model.loadMore()
        advanceUntilIdle()
        assertEquals(2, model.results.items.size)
    }

    @Test
    fun pageFailure_keepsEarlierResults() = runTest {
        val model = CatalogueSearchViewModel(MockCatalogueRepository(MockScenario.Error))
        model.updateText("e")
        advanceUntilIdle()
        assertEquals(CatalogueError.Unavailable, model.results.error)
        model.loadMore()
        advanceUntilIdle()
        assertEquals(3, model.results.items.size)
        model.loadMore()
        advanceUntilIdle()
        assertEquals(CatalogueError.Unavailable, model.results.error)
        assertEquals(3, model.results.items.size)
        model.loadMore()
        advanceUntilIdle()
        assertEquals(6, model.results.items.size)
    }

    @Test
    fun invalidInput_isShownWithoutRequest() = runTest {
        val repository = RecordingRepository()
        val model = CatalogueSearchViewModel(repository)
        model.selectField(CatalogueSearchField.PokedexNumber)
        model.updateText("Eevee")
        advanceUntilIdle()
        assertEquals(CatalogueSearchInputError.InvalidPokedexNumber, model.inputError)
        assertNull(model.submitted)
        model.loadMore()
        advanceUntilIdle()
        assertTrue(repository.queries.isEmpty())
        model.selectField(CatalogueSearchField.Name)
        assertNull(model.inputError)
        advanceUntilIdle()
        assertEquals(listOf(CatalogueSearchQuery(text = "Eevee")), repository.queries)
        model.reset()
        assertEquals(CatalogueSearchQuery(), model.query)
        assertFalse(model.active)
        assertNull(model.submitted)
    }

    @Test
    fun invalidResponses_areReported() = runTest {
        val wrongExtension = RecordingRepository(override = CataloguePage(MockCards.take(1), null))
        val model = CatalogueSearchViewModel(wrongExtension)
        model.selectExtension("pre")
        advanceUntilIdle()
        assertEquals(CatalogueError.InvalidResponse, model.results.error)
        model.selectExtension(null)
        model.selectCategory(CardCategory.Promo)
        advanceUntilIdle()
        assertEquals(CatalogueError.InvalidResponse, model.results.error)
        val brokenPage = RecordingRepository(override = CataloguePage(emptyList(), 2))
        val other = CatalogueSearchViewModel(brokenPage)
        other.updateText("Eevee")
        advanceUntilIdle()
        assertEquals(CatalogueError.InvalidResponse, other.results.error)
    }

    @Test
    fun scenarioChange_resetsTheSearch() = runTest {
        val model = CatalogueSearchViewModel()
        model.updateText("Eevee")
        advanceUntilIdle()
        model.useScenario(MockScenario.Success)
        assertEquals("Eevee", model.query.text)
        model.useScenario(MockScenario.Empty)
        assertFalse(model.active)
        model.updateText("Eevee")
        advanceUntilIdle()
        assertTrue(model.results.items.isEmpty())
        assertNull(model.results.error)
    }

    /** Delegates to the mock, optionally holding each response until the test completes it. */
    private class RecordingRepository(
        private val suspended: Boolean = false,
        private val override: CataloguePage<CatalogueCard>? = null
    ) : CatalogueRepository by MockCatalogueRepository() {
        private val mock = MockCatalogueRepository()
        val queries = mutableListOf<CatalogueSearchQuery>()
        val pending = mutableListOf<CompletableDeferred<Unit>>()

        fun complete(index: Int) = pending[index].complete(Unit)

        override suspend fun search(
            query: CatalogueSearchQuery,
            page: Int
        ): CatalogueResponse<CataloguePage<CatalogueCard>> {
            queries += query
            if (suspended) CompletableDeferred<Unit>().also { pending += it }.await()
            return override?.let { CatalogueResponse.Success(it) } ?: mock.search(query, page)
        }
    }
}

private const val SEARCH_DEBOUNCE = 300L
