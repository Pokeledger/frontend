package ca.cstjean.pokeledger.ui.binders

import ca.cstjean.pokeledger.domain.binders.AddToBinderResult
import ca.cstjean.pokeledger.domain.binders.BindersResult
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
class CardBindersViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeBinderRepository()
    private val holo = Possession("p-holo", card(), Finish.HOLO, 2)
    private val normal = Possession("p-normal", card(), Finish.NORMAL, 1)
    private val family = summary("b1", "Famille Évoli", possessionIds = setOf("p-holo"))
    private val trade = summary("b2", "À échanger", count = 0)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.loaded(): CardBindersViewModel {
        repository.listResult = BindersResult.Success(listOf(family, trade))
        return CardBindersViewModel(repository).also {
            it.load("eevee")
            advanceUntilIdle()
        }
    }

    @Test
    fun theBinders_areReadForTheCard_andTellWhichPossessionsTheyHold() = runTest(dispatcher) {
        repository.holdList()
        val viewModel = CardBindersViewModel(repository)

        viewModel.load("eevee")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoading)
        repository.answerList(BindersResult.Success(listOf(family, trade)))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(listOf("eevee"), repository.listCards)
        assertEquals(listOf(family), state.holdingAny)
        assertEquals(listOf(family), state.holding(holo))
        assertTrue(state.holding(normal).isEmpty())
    }

    @Test
    fun aFailure_isKept_andRetryReadsAgain() = runTest(dispatcher) {
        repository.listResult = BindersResult.Failed(RequestFailure.NETWORK)
        val viewModel = CardBindersViewModel(repository)
        viewModel.retry() // no card yet: nothing to read
        advanceUntilIdle()
        assertTrue(repository.listCards.isEmpty())
        viewModel.load("eevee")
        advanceUntilIdle()
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)

        repository.listResult = BindersResult.Success(listOf(family))
        viewModel.retry()
        advanceUntilIdle()

        assertNull(viewModel.state.value.failure)
        assertEquals(listOf(family), viewModel.state.value.binders)
    }

    @Test
    fun placing_isConfirmedByTheServer_beforeItIsAnnounced_andTheListIsReadAgain() =
        runTest(dispatcher) {
            val viewModel = loaded()
            repository.holdAdd()

            viewModel.place(trade, holo)
            advanceUntilIdle()

            assertEquals("b2", viewModel.state.value.placingIn)
            assertNull(viewModel.state.value.placedIn)
            viewModel.place(family, normal) // one placement at a time
            assertEquals(listOf("b2" to "p-holo"), repository.added)

            repository.listResult = BindersResult.Success(
                listOf(family, trade.copy(possessionIds = setOf("p-holo")))
            )
            repository.answerAdd(AddToBinderResult.Added)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertNull(state.placingIn)
            assertEquals("À échanger", state.placedIn)
            assertNull(state.placeError)
            assertEquals(2, state.holdingAny.size)
            assertEquals(2, repository.listCards.size)
        }

    @Test
    fun aPossessionAlreadyInTheBinder_isNeverSentAgain() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.place(family, holo)
        advanceUntilIdle()

        assertTrue(repository.added.isEmpty())
    }

    @Test
    fun theRefusals_leaveNothingChanged_andAreExplained() = runTest(dispatcher) {
        val viewModel = loaded()
        listOf(
            AddToBinderResult.AlreadyIn to PlaceError.AlreadyIn,
            AddToBinderResult.PossessionNotFound to PlaceError.PossessionGone,
            AddToBinderResult.BinderNotFound to PlaceError.BinderGone
        ).forEach { (result, error) ->
            repository.addResult = result
            val reads = repository.listCards.size

            viewModel.place(trade, holo)
            advanceUntilIdle()

            assertEquals(error, viewModel.state.value.placeError)
            assertNull(viewModel.state.value.placedIn)
            // What the server knows is read again, since the screen was out of date.
            assertEquals(reads + 1, repository.listCards.size)
        }
    }

    @Test
    fun aNetworkFailure_isReported_andTheBindersAreReadAgain() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.addResult = AddToBinderResult.Failed(RequestFailure.NETWORK)
        val reads = repository.listCards.size

        viewModel.place(trade, holo)
        advanceUntilIdle()

        assertEquals(PlaceError.Request(RequestFailure.NETWORK), viewModel.state.value.placeError)
        assertEquals(listOf(family, trade), viewModel.state.value.binders)
        // A lost answer may have been applied (P2A26E1-221): the server is asked which binders hold the card.
        assertEquals(reads + 1, repository.listCards.size)

        repository.addResult = AddToBinderResult.Added
        viewModel.place(trade, holo)
        advanceUntilIdle()
        assertNull(viewModel.state.value.placeError)
        assertEquals("À échanger", viewModel.state.value.placedIn)
    }

    @Test
    fun closing_clearsTheMessages() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.place(trade, holo)
        advanceUntilIdle()
        assertEquals("À échanger", viewModel.state.value.placedIn)

        viewModel.clearMessages()

        assertNull(viewModel.state.value.placedIn)
        assertNull(viewModel.state.value.placeError)
    }

    @Test
    fun anotherCard_startsFromBlank() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.place(trade, holo)
        advanceUntilIdle()

        viewModel.load("pikachu")
        advanceUntilIdle()

        assertNull(viewModel.state.value.placedIn)
        assertEquals("pikachu", viewModel.state.value.cardId)
    }

    @Test
    fun placingBeforeACardIsLoaded_doesNothing() = runTest(dispatcher) {
        val viewModel = CardBindersViewModel(repository)

        viewModel.place(trade, holo)
        advanceUntilIdle()

        assertTrue(repository.added.isEmpty())
    }

    @Test
    fun aSingleBinder_closesThePicker_onceTheCardIsPlacedInIt() = runTest(dispatcher) {
        repository.listResult = BindersResult.Success(listOf(trade))
        val viewModel = CardBindersViewModel(repository)
        viewModel.load("eevee")
        advanceUntilIdle()

        viewModel.place(trade, holo)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.closeRequested)
        // The confirmation stays for the card detail; consuming the request does not drop it.
        viewModel.consumeClose()
        assertFalse(viewModel.state.value.closeRequested)
        assertEquals("À échanger", viewModel.state.value.placedIn)
    }

    @Test
    fun whenTheOtherBindersAlreadyHoldThePossession_thePickerCloses() = runTest(dispatcher) {
        val loaded = loaded()

        // « Famille Évoli » holds the holo copy already: placing it in « À échanger » leaves nothing to do.
        loaded.place(trade, holo)
        advanceUntilIdle()

        assertTrue(loaded.state.value.closeRequested)
    }

    @Test
    fun whenAnotherBinderLacksTheCard_thePickerStaysOpen() = runTest(dispatcher) {
        val empty = summary("b3", "Vide", count = 0)
        repository.listResult = BindersResult.Success(listOf(family, trade, empty))
        val viewModel = CardBindersViewModel(repository)
        viewModel.load("eevee")
        advanceUntilIdle()

        // After « À échanger », « Vide » still lacks the card; « Famille Évoli » holds it (holo) already.
        viewModel.place(trade, normal)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.closeRequested)
        assertEquals("À échanger", viewModel.state.value.placedIn)
    }

    @Test
    fun aBinderHoldingTheCardInAnotherFinish_isNotOfferedAgain() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.place(family, normal)
        advanceUntilIdle()

        assertTrue(repository.added.isEmpty())
    }

    @Test
    fun aRefusedPlacement_neverClosesThePicker() = runTest(dispatcher) {
        repository.listResult = BindersResult.Success(listOf(trade))
        val viewModel = CardBindersViewModel(repository)
        viewModel.load("eevee")
        advanceUntilIdle()
        repository.addResult = AddToBinderResult.Failed(RequestFailure.NETWORK)

        viewModel.place(trade, holo)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.closeRequested)
    }

    @Test
    fun theSearch_waitsForAPause_thenReadsTheMatchingBindersFromTheServer() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.listResult = BindersResult.Success(listOf(trade))

        viewModel.search("éch")
        viewModel.search("échan")
        assertTrue(viewModel.state.value.isSearching)
        assertEquals("échan", viewModel.state.value.query)
        advanceTimeBy(100)
        assertEquals(listOf<String?>(null), repository.listNames)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf<String?>(null, "échan"), repository.listNames)
        assertEquals(listOf(trade), state.results)
        assertEquals(listOf(trade), state.shown)
        assertFalse(state.isSearching)
        // The whole list is kept apart: the card detail still knows every binder.
        assertEquals(listOf(family, trade), state.binders)
    }

    @Test
    fun aBlankSearch_listsEveryBinderAgain_withoutAskingTheServer() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.search("fam")
        advanceUntilIdle()
        val reads = repository.listNames.size

        viewModel.search("   ")
        advanceUntilIdle()

        assertNull(viewModel.state.value.results)
        assertEquals(listOf(family, trade), viewModel.state.value.shown)
        assertEquals(reads, repository.listNames.size)
    }

    @Test
    fun anOlderSearchAnswer_neverReplacesANewerOne() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdList()

        viewModel.search("fam")
        advanceTimeBy(400) // the first request is now waiting for its answer
        repository.listResult = BindersResult.Success(listOf(trade))
        viewModel.search("éch")
        repository.answerList(BindersResult.Success(listOf(family)))
        advanceUntilIdle()

        assertEquals(listOf(trade), viewModel.state.value.results)
    }

    @Test
    fun aFailedSearch_isReported_andTheFullListStaysUsable() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.listResult = BindersResult.Failed(RequestFailure.NETWORK)

        viewModel.search("fam")
        advanceUntilIdle()

        assertEquals(RequestFailure.NETWORK, viewModel.state.value.searchFailure)
        assertFalse(viewModel.state.value.isSearching)
        assertEquals(listOf(family, trade), viewModel.state.value.binders)
        viewModel.search("")
        assertNull(viewModel.state.value.searchFailure)
    }

    @Test
    fun aSearchWithoutACard_isIgnored() = runTest(dispatcher) {
        val viewModel = CardBindersViewModel(repository)

        viewModel.search("fam")
        advanceUntilIdle()

        assertTrue(repository.listNames.isEmpty())
        assertFalse(viewModel.state.value.isSearching)
    }

    @Test
    fun afterAPlacement_theSearchResultsAreReadAgain() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.search("éch")
        advanceUntilIdle()
        val reads = repository.listNames.size

        viewModel.place(trade, normal)
        advanceUntilIdle()

        // The whole list, then the search again: what the server holds changed.
        assertEquals(reads + 2, repository.listNames.size)
        assertEquals("éch", repository.listNames.last())
    }

    @Test
    fun closingThePicker_clearsTheSearchAndTheMessages() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.search("fam")
        advanceUntilIdle()
        viewModel.place(trade, normal)
        advanceUntilIdle()

        viewModel.clearMessages()

        val state = viewModel.state.value
        assertEquals("", state.query)
        assertNull(state.results)
        assertNull(state.placedIn)
        assertFalse(state.closeRequested)
    }
}
