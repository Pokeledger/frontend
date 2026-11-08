package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.InventorySort
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
class SetInventoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeInventoryRepository()
    private val holo = Possession("p1", card(), Finish.HOLO, 2)
    private val normal = Possession("p2", card(), Finish.NORMAL, 3)
    private val other = Possession("p3", card("jolteon", "Jolteon"), Finish.NORMAL, 1)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun page(vararg items: Possession, page: Int = 1, total: Int = items.size) =
        InventoryResult.Success(PagedResult(items.toList(), page, total))

    private fun TestScope.opened(result: InventoryResult = page(holo, normal, other)) =
        SetInventoryViewModel(repository).also {
            repository.listResult = result
            it.open("sv3pt5", "151")
            advanceUntilIdle()
        }

    @Test
    fun opening_readsTheCardsOfThatExtensionOnly_andGroupsTheFinishes() = runTest(dispatcher) {
        val viewModel = opened()

        val state = viewModel.state.value
        assertEquals("151", state.setName)
        assertFalse(state.isLoading)
        assertEquals(listOf("eevee", "jolteon"), state.cards.map { it.card.id })
        assertEquals(5, state.cards[0].total)
        assertEquals(
            InventoryFilter(setId = "sv3pt5", sort = InventorySort.SET),
            repository.filters.single()
        )
        assertEquals(listOf(1), repository.listCalls)
    }

    @Test
    fun beforeTheAnswer_itIsLoading() = runTest(dispatcher) {
        repository.holdList()
        val viewModel = SetInventoryViewModel(repository)

        assertTrue(viewModel.state.value.isLoading)
        viewModel.open("sv3pt5", "151")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoading)
        repository.answerList(page(holo))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun thePersonalCards_areAskedWithTheirOwnKey_andHaveNoName() = runTest(dispatcher) {
        val viewModel = SetInventoryViewModel(repository)
        repository.listResult = page(holo)

        viewModel.open(InventoryFilter.PERSONAL_SET, null)
        advanceUntilIdle()

        assertNull(viewModel.state.value.setName)
        assertEquals(InventoryFilter.PERSONAL_SET, repository.filters.single().setId)
    }

    @Test
    fun showingTheSameExtensionAgain_readsItAgain_andAnotherOneStartsFromBlank() =
        runTest(dispatcher) {
            val viewModel = opened()

            viewModel.open("sv3pt5", "151")
            advanceUntilIdle()
            assertEquals(listOf(1, 1), repository.listCalls)

            repository.listResult = page(other)
            viewModel.open("sv8pt5", "Prismatic Evolutions")
            advanceUntilIdle()
            assertEquals("Prismatic Evolutions", viewModel.state.value.setName)
            assertEquals(listOf("jolteon"), viewModel.state.value.cards.map { it.card.id })
        }

    @Test
    fun loadMore_appendsTheNextPage_untilThereIsNoMore() = runTest(dispatcher) {
        val viewModel = opened(page(holo, total = 25))
        assertTrue(viewModel.state.value.hasMore)

        repository.listResult = page(other, page = 2, total = 25)
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(1, 2), repository.listCalls)
        assertEquals(listOf("eevee", "jolteon"), viewModel.state.value.cards.map { it.card.id })
        assertEquals(
            InventoryFilter(setId = "sv3pt5", sort = InventorySort.SET),
            repository.filters.last()
        )
        repository.listResult = page(page = 3, total = 25)
        viewModel.loadMore()
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(listOf(1, 2, 3), repository.listCalls)
    }

    @Test
    fun aFailureOfTheFirstPage_isKept_andRetryReadsAgain() = runTest(dispatcher) {
        val viewModel = opened(InventoryResult.Failed(RequestFailure.NETWORK))
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isLoading)

        repository.listResult = page(holo)
        viewModel.retry()
        advanceUntilIdle()

        assertNull(viewModel.state.value.failure)
        assertEquals(1, viewModel.state.value.cards.size)
    }

    @Test
    fun aFailureOfTheNextPage_keepsTheCardsShown() = runTest(dispatcher) {
        val viewModel = opened(page(holo, total = 25))

        repository.listResult = InventoryResult.Failed(RequestFailure.SERVER)
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.cards.size)
        assertEquals(RequestFailure.SERVER, viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isLoadingMore)
    }

    @Test
    fun anOlderAnswer_neverReplacesANewerReading() = runTest(dispatcher) {
        val viewModel = SetInventoryViewModel(repository)
        repository.holdList()
        viewModel.open("sv3pt5", "151")
        advanceUntilIdle()

        repository.listResult = page(other)
        viewModel.open("sv3pt5", "151")
        advanceUntilIdle()
        repository.answerList(page(holo))
        advanceUntilIdle()

        assertEquals(listOf("jolteon"), viewModel.state.value.cards.map { it.card.id })
    }

    @Test
    fun withoutAnExtension_nothingIsRead() = runTest(dispatcher) {
        val viewModel = SetInventoryViewModel(repository)

        viewModel.retry()
        viewModel.loadMore()
        advanceUntilIdle()

        assertTrue(repository.listCalls.isEmpty())
    }
}
