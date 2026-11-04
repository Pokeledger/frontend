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
class CatalogueExtensionOptionsTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadingAndRetry_doNotChangeSearchCriteria() = runTest {
        val model = CatalogueSearchViewModel(MockCatalogueRepository(MockScenario.Offline))
        assertTrue(model.extensionOptions.loading)
        model.loadExtensionOptions()
        advanceUntilIdle()
        assertEquals(CatalogueError.Offline, model.extensionOptions.error)
        model.selectCategory(CardCategory.Promo)
        model.loadExtensionOptions()
        advanceUntilIdle()
        assertEquals(MockExtensions.filter { it.supported }, model.extensionOptions.items)
        assertNull(model.extensionOptions.error)
        assertFalse(model.extensionOptions.loading)
        assertEquals(CardCategory.Promo, model.query.category)
    }

    @Test
    fun scenarioChange_cancelsOptionsAndReloadsTheDedicatedSource() = runTest {
        val model = CatalogueSearchViewModel()
        model.useScenario(MockScenario.Empty)
        advanceUntilIdle()
        assertTrue(model.extensionOptions.items.isEmpty())
        assertNull(model.extensionOptions.error)
        model.useScenario(MockScenario.Success)
        advanceUntilIdle()
        assertEquals(MockExtensions.filter { it.supported }, model.extensionOptions.items)
    }

    @Test
    fun invalidOptions_areExplicitFailures() = runTest {
        listOf(
            listOf(MockExtensions.first(), MockExtensions.first()),
            listOf(CatalogueExtension("", "Invalid")),
            listOf(MockExtensions.last())
        ).forEach { items ->
            val repository = object : CatalogueRepository by MockCatalogueRepository() {
                override suspend fun extensionOptions() = CatalogueResponse.Success(items)
            }
            val model = CatalogueSearchViewModel(repository)
            advanceUntilIdle()
            assertEquals(CatalogueError.InvalidResponse, model.extensionOptions.error)
            assertTrue(model.extensionOptions.items.isEmpty())
        }
    }
}
