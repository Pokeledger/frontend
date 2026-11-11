package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.PokemonSpecies
import ca.cstjean.pokeledger.domain.catalog.SharedPokemon
import ca.cstjean.pokeledger.domain.catalog.SharedSets
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** The Pokémon filter of the Inventaire and Doubles tabs (P2A26E1-147), combined with the others. */
@OptIn(ExperimentalCoroutinesApi::class)
class InventoryPokemonFilterTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeInventoryRepository()
    private val catalog = FakeCatalogRepository()
    private val pokemon = SharedPokemon(catalog)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun theFilters_areHiddenAtFirst_andCountedOnTheirToggle() = runTest(dispatcher) {
        val viewModel =
            InventoryViewModel(repository, SharedSets(catalog), InventoryChanges(), pokemon)
        assertEquals(false, viewModel.state.value.filtersOpen)

        viewModel.toggleFilters()
        viewModel.onFinishChange(Finish.HOLO)
        viewModel.onPokemonChange(133)
        advanceUntilIdle()

        assertEquals(true, viewModel.state.value.filtersOpen)
        assertEquals(2, viewModel.state.value.activeFilters)
        viewModel.toggleFilters()
        assertEquals(false, viewModel.state.value.filtersOpen)
    }

    @Test
    fun thePokemonAreOffered_andTheChoiceIsSentWithTheOtherFilters() = runTest(dispatcher) {
        repository.listResult = InventoryResult.Success(
            PagedResult(listOf(Possession("p1", card(), Finish.HOLO, 2)), 1, 1)
        )
        val viewModel =
            DuplicatesViewModel(repository, SharedSets(catalog), InventoryChanges(), pokemon)
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(
            listOf(PokemonSpecies(25, "Pikachu"), PokemonSpecies(133, "Eevee")),
            viewModel.state.value.pokemon
        )

        viewModel.onFinishChange(Finish.HOLO)
        viewModel.onPokemonChange(133)
        advanceUntilIdle()

        val sent = repository.filters.last()
        assertEquals(133, sent.pokemon)
        assertEquals(Finish.HOLO, sent.finish)
        viewModel.clearFilters()
        advanceUntilIdle()
        assertNull(repository.filters.last().pokemon)
        // Read once for the session; a pull reads it again.
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(1, catalog.pokemonCalls)
    }
}
