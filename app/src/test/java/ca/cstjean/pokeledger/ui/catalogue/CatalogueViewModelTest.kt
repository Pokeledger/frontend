package ca.cstjean.pokeledger.ui.catalogue

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun journey_retainsLoadedPagesAndCategoryWhenReturningFromDetails() = runTest {
        val model = CatalogueViewModel()
        assertTrue(model.extensions.loading)
        model.loadExtensions()
        advanceUntilIdle()
        assertEquals(3, model.extensions.items.size)
        model.loadExtensions()
        advanceUntilIdle()
        model.loadExtensions()
        assertEquals(4, model.extensions.items.size)
        model.openExtension(model.extensions.items.first())
        model.loadCards()
        advanceUntilIdle()
        model.loadCards()
        advanceUntilIdle()
        assertEquals(6, model.cards.items.size)
        model.loadCards()
        model.selectCategory(CardCategory.Pokemon)
        advanceUntilIdle()
        model.loadCards()
        advanceUntilIdle()
        val before = model.cards
        val filters = CatalogueSearchFilters("flare", CardRarity.Rare, CardFinish.Holo)
        model.updateFilters(filters)
        assertTrue(model.filters.active)
        model.openCard("mock-151-136")
        assertTrue(model.detail.loading)
        advanceUntilIdle()
        assertEquals("Flareon", model.detail.card?.name)
        model.back()
        assertEquals(before, model.cards)
        assertEquals(filters, model.filters)
        assertEquals(CardCategory.Pokemon, model.category)
        assertEquals("151", model.selectedExtension?.id)
        model.back()
        assertNull(model.selectedExtension)
        assertEquals(4, model.extensions.items.size)
        model.openExtension(MockExtensions[1])
        advanceUntilIdle()
        assertFalse(model.filters.active)
        model.back()
        model.loadCards()
        model.openExtension(MockExtensions.last())
        assertEquals(CatalogueError.Forbidden, model.extensions.error)
    }

    @Test
    fun retry_preservesEarlierPagesAndDetailContext() = runTest {
        val model = CatalogueViewModel(MockCatalogueRepository(MockScenario.Error))
        advanceUntilIdle()
        assertEquals(CatalogueError.Unavailable, model.extensions.error)
        model.loadExtensions()
        advanceUntilIdle()
        model.loadExtensions()
        advanceUntilIdle()
        assertEquals(3, model.extensions.items.size)
        model.loadExtensions()
        advanceUntilIdle()
        model.openExtension(MockExtensions.first())
        advanceUntilIdle()
        assertTrue(model.cards.items.isEmpty())
        assertEquals(CatalogueError.Unavailable, model.cards.error)
        model.loadCards()
        advanceUntilIdle()
        model.loadCards()
        advanceUntilIdle()
        assertEquals(3, model.cards.items.size)
        assertEquals(CatalogueError.Unavailable, model.cards.error)
        model.loadCards()
        advanceUntilIdle()
        assertEquals(6, model.cards.items.size)
        model.openCard("mock-151-133")
        advanceUntilIdle()
        assertEquals(CatalogueError.Unavailable, model.detail.error)
        model.openCard("mock-151-133")
        advanceUntilIdle()
        assertEquals("Eevee", model.detail.card?.name)
    }

    @Test
    fun scenarioSwitchAndNavigation_cancelObsoleteRequests() = runTest {
        val model = CatalogueViewModel()
        model.selectScenario(MockScenario.Empty)
        advanceUntilIdle()
        assertTrue(model.extensions.items.isEmpty())
        assertNull(model.extensions.nextPage)
        model.loadExtensions()
        assertTrue(model.extensions.loading)
        advanceUntilIdle()
        model.selectScenario(MockScenario.MissingData)
        advanceUntilIdle()
        model.openExtension(MockExtensions.first())
        model.selectCategory(CardCategory.Trainer)
        model.selectCategory(CardCategory.Energy)
        advanceUntilIdle()
        assertEquals(CardCategory.Energy, model.cards.items.single().category)
        model.openCard("mock-151-energy")
        model.back()
        advanceUntilIdle()
        assertNull(model.detail.id)
        model.openCard("mock-151-energy")
        model.selectScenario(MockScenario.Success)
        advanceUntilIdle()
        assertNull(model.detail.id)
        assertNull(model.selectedExtension)
        assertEquals(MockScenario.Success, model.scenario)
        model.openExtension(MockExtensions.first())
        model.back()
        advanceUntilIdle()
        assertTrue(model.cards.items.isEmpty())
        assertFalse(model.cards.loading)
    }

    @Test
    fun invalidBackendResponses_areReportedWithoutLosingContext() = runTest {
        val repository = object : CatalogueRepository {
            override suspend fun extensionOptions() =
                CatalogueResponse.Success(MockExtensions.filter { it.supported })

            override suspend fun extensions(page: Int) =
                CatalogueResponse.Success(CataloguePage(MockExtensions.take(1), page))

            override suspend fun cards(extensionId: String, category: CardCategory?, page: Int) =
                CatalogueResponse.Success(CataloguePage(MockCards.takeLast(1), null))

            override suspend fun card(id: String) = CatalogueResponse.Success(MockCards.last())

            override suspend fun search(query: CatalogueSearchQuery, page: Int) =
                CatalogueResponse.Success(CataloguePage(MockCards, null))
        }
        val model = CatalogueViewModel(repository)
        advanceUntilIdle()
        assertEquals(CatalogueError.InvalidResponse, model.extensions.error)
        model.openExtension(MockExtensions.first())
        advanceUntilIdle()
        assertEquals(CatalogueError.InvalidResponse, model.cards.error)
        model.openCard("mock-151-133")
        advanceUntilIdle()
        assertEquals(CatalogueError.InvalidResponse, model.detail.error)
        assertEquals("151", model.selectedExtension?.id)
    }

    @Test
    fun unsupportedExtension_afterTerminalPage_canBeRetried() = runTest {
        val model = CatalogueViewModel()
        advanceUntilIdle()
        model.loadExtensions()
        advanceUntilIdle()
        assertNull(model.extensions.nextPage)
        model.openExtension(MockExtensions.last())
        assertEquals(CatalogueError.Forbidden, model.extensions.error)

        model.loadExtensions()
        advanceUntilIdle()

        assertNull(model.extensions.error)
        assertEquals(MockExtensions.take(3), model.extensions.items)
        assertEquals(2, model.extensions.nextPage)
        assertNull(model.selectedExtension)
    }
}
