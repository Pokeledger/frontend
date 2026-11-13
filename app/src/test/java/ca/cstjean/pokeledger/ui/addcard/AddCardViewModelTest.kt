package ca.cstjean.pokeledger.ui.addcard

import androidx.lifecycle.SavedStateHandle
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.catalog.VerifyResult
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.CreateCardResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityError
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddCardViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val catalog = FakeCatalogRepository()
    private val inventory = FakeInventoryRepository()
    private val savedState = SavedStateHandle()
    private val eevee = card()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        inventory.addResult = AddResult.Success(Possession("p1", eevee, Finish.NORMAL, 1))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(): AddCardViewModel {
        val viewModel = AddCardViewModel(catalog, inventory, savedState)
        advanceUntilIdle()
        return viewModel
    }

    private fun TestScope.selected(card: CatalogCard = eevee) = viewModel().also {
        it.selectCard(card)
        advanceUntilIdle()
    }

    // --- Search ---

    @Test
    fun openingTheFlow_listsTheCatalog() = runTest(dispatcher) {
        val viewModel = viewModel()

        assertEquals(listOf("" to 1), catalog.searches)
        assertEquals(listOf(eevee), viewModel.state.value.cards)
        assertFalse(viewModel.state.value.isSearching)
        assertEquals(AddStep.SEARCH, viewModel.state.value.step)
    }

    @Test
    fun searching_showsTheLoadingStateThenTheResult() = runTest(dispatcher) {
        val viewModel = viewModel()
        catalog.holdSearch()
        viewModel.onQueryChange("vap")

        viewModel.search()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isSearching)

        catalog.answerSearch(
            SearchResult.Success(PagedResult(listOf(card("vap", "Vaporeon")), 1, 1))
        )
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isSearching)
        assertEquals(listOf("vap"), viewModel.state.value.cards.map { it.id })
        assertEquals("vap", savedState.get<String>("add_query"))
    }

    @Test
    fun aNewSearch_dropsTheOlderOne() = runTest(dispatcher) {
        val viewModel = viewModel()
        catalog.holdSearch()
        viewModel.search()
        advanceUntilIdle()
        catalog.answerSearch(SearchResult.Success(PagedResult(listOf(card("old")), 1, 1)))
        catalog.searchResult = SearchResult.Success(PagedResult(listOf(card("new")), 1, 1))
        viewModel.onQueryChange("n")
        viewModel.search()
        advanceUntilIdle()

        assertEquals(listOf("new"), viewModel.state.value.cards.map { it.id })
    }

    @Test
    fun aSearchFailure_clearsTheListAndCanBeRetried() = runTest(dispatcher) {
        catalog.searchResult = SearchResult.Failed(RequestFailure.NETWORK)
        val viewModel = viewModel()

        assertEquals(RequestFailure.NETWORK, viewModel.state.value.searchFailure)
        assertTrue(viewModel.state.value.cards.isEmpty())

        catalog.searchResult = SearchResult.Success(PagedResult(listOf(eevee), 1, 1))
        viewModel.search()
        advanceUntilIdle()

        assertNull(viewModel.state.value.searchFailure)
        assertEquals(listOf(eevee), viewModel.state.value.cards)
    }

    @Test
    fun loadMore_appendsTheNextPage() = runTest(dispatcher) {
        catalog.searchResult = SearchResult.Success(PagedResult(listOf(eevee), 1, 11))
        val viewModel = viewModel()
        assertTrue(viewModel.state.value.hasMore)

        catalog.searchResult = SearchResult.Success(PagedResult(listOf(card("b")), 2, 11))
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf("eevee", "b"), viewModel.state.value.cards.map { it.id })
        assertFalse(viewModel.state.value.hasMore)
        assertEquals(listOf("" to 1, "" to 2), catalog.searches)

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(2, catalog.searches.size)
    }

    @Test
    fun loadMore_failureKeepsTheCardsAndIgnoresRepeatedTaps() = runTest(dispatcher) {
        catalog.searchResult = SearchResult.Success(PagedResult(listOf(eevee), 1, 11))
        val viewModel = viewModel()
        catalog.holdSearch()

        viewModel.loadMore()
        viewModel.loadMore()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoadingMore)
        catalog.answerSearch(SearchResult.Failed(RequestFailure.SERVER))
        advanceUntilIdle()

        assertEquals(2, catalog.searches.size)
        assertEquals(listOf(eevee), viewModel.state.value.cards)
        assertEquals(RequestFailure.SERVER, viewModel.state.value.searchFailure)
        assertFalse(viewModel.state.value.isLoadingMore)
    }

    // --- Card, finish and quantity ---

    @Test
    fun choosingACard_startsOnNormalWithOneCopy() = runTest(dispatcher) {
        val viewModel = selected()

        val state = viewModel.state.value
        assertEquals(AddStep.DETAILS, state.step)
        assertEquals(eevee, state.selected)
        assertEquals(Finish.NORMAL, state.finish)
        assertEquals("1", state.quantityText)
    }

    @Test
    fun aCardWithoutNormal_startsOnItsFirstFinish() = runTest(dispatcher) {
        val viewModel = selected(card("holo-only", finishes = listOf(Finish.HOLO)))

        assertEquals(Finish.HOLO, viewModel.state.value.finish)
    }

    @Test
    fun invalidQuantities_blockTheConfirmationAndKeepTheInput() = runTest(dispatcher) {
        val viewModel = selected()
        val cases = mapOf(
            "" to QuantityError.REQUIRED,
            "1.5" to QuantityError.NOT_INTEGER,
            "0" to QuantityError.NOT_POSITIVE,
            "-3" to QuantityError.NOT_POSITIVE,
            "99999999999" to QuantityError.TOO_LARGE
        )

        cases.forEach { (text, error) ->
            viewModel.onQuantityChange(text)
            viewModel.confirm()
            advanceUntilIdle()

            assertEquals(error, viewModel.state.value.quantityError)
            assertEquals(text, viewModel.state.value.quantityText)
            assertFalse(viewModel.state.value.isSubmitting)
        }
        assertTrue(inventory.additions.isEmpty())
    }

    @Test
    fun editingTheQuantity_clearsItsError() = runTest(dispatcher) {
        val viewModel = selected()
        viewModel.onQuantityChange("0")
        viewModel.confirm()

        viewModel.onQuantityChange("2")

        assertNull(viewModel.state.value.quantityError)
    }

    @Test
    fun confirming_addsTheChosenFinishAndQuantity() = runTest(dispatcher) {
        val viewModel = selected()
        viewModel.selectFinish(Finish.HOLO)
        viewModel.onQuantityChange(" 12000 ")

        viewModel.confirm()
        advanceUntilIdle()

        assertEquals(
            listOf(FakeInventoryRepository.Addition("eevee", Finish.HOLO, 12_000)),
            inventory.additions
        )
        assertNotNull(viewModel.state.value.added)
        assertFalse(viewModel.state.value.isSubmitting)
    }

    @Test
    fun repeatedTaps_sendOneRequest() = runTest(dispatcher) {
        val viewModel = selected()
        inventory.holdAdd()

        viewModel.confirm()
        viewModel.confirm()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isSubmitting)
        viewModel.confirm()
        inventory.answerAdd(AddResult.Success(Possession("p1", eevee, Finish.NORMAL, 1)))
        advanceUntilIdle()
        viewModel.confirm()
        advanceUntilIdle()

        assertEquals(1, inventory.additions.size)
        assertNotNull(viewModel.state.value.added)
    }

    @Test
    fun anError_keepsTheInputAndAllowsARetry() = runTest(dispatcher) {
        val viewModel = selected()
        viewModel.selectFinish(Finish.REVERSE)
        viewModel.onQuantityChange("4")
        inventory.addResult = AddResult.Failed(RequestFailure.NETWORK)

        viewModel.confirm()
        advanceUntilIdle()

        val failed = viewModel.state.value
        assertEquals(AddFailure.Request(RequestFailure.NETWORK), failed.failure)
        assertEquals(eevee, failed.selected)
        assertEquals(Finish.REVERSE, failed.finish)
        assertEquals("4", failed.quantityText)
        assertNull(failed.added)
        assertFalse(failed.isSubmitting)

        inventory.addResult = AddResult.Success(Possession("p1", eevee, Finish.REVERSE, 4))
        viewModel.confirm()
        advanceUntilIdle()

        assertEquals(2, inventory.additions.size)
        assertNotNull(viewModel.state.value.added)
        assertNull(viewModel.state.value.failure)
    }

    @Test
    fun refusals_areShownWithoutLosingTheInput() = runTest(dispatcher) {
        val viewModel = selected()

        fun refuse(result: AddResult) {
            inventory.addResult = result
            viewModel.confirm()
            advanceUntilIdle()
        }

        refuse(AddResult.CardNotFound)
        assertEquals(AddFailure.CardNotFound, viewModel.state.value.failure)
        refuse(AddResult.FinishNotAvailable)
        assertEquals(AddFailure.FinishNotAvailable, viewModel.state.value.failure)
        refuse(AddResult.QuantityOverflow)
        assertEquals(AddFailure.Overflow, viewModel.state.value.failure)
        refuse(AddResult.InvalidQuantity(QuantityError.NOT_POSITIVE))
        assertEquals(QuantityError.NOT_POSITIVE, viewModel.state.value.quantityError)
        assertEquals(eevee, viewModel.state.value.selected)
        assertNull(viewModel.state.value.added)
    }

    @Test
    fun theStepper_staysBetweenOneAndTheLargestInt() = runTest(dispatcher) {
        val viewModel = selected()

        viewModel.decreaseQuantity()
        assertEquals("1", viewModel.state.value.quantityText)
        viewModel.increaseQuantity()
        viewModel.increaseQuantity()
        assertEquals("3", viewModel.state.value.quantityText)
        viewModel.decreaseQuantity()
        assertEquals("2", viewModel.state.value.quantityText)
        viewModel.onQuantityChange("abc")
        viewModel.increaseQuantity()
        assertEquals("1", viewModel.state.value.quantityText)
        viewModel.onQuantityChange(Int.MAX_VALUE.toString())
        viewModel.increaseQuantity()
        assertEquals(Int.MAX_VALUE.toString(), viewModel.state.value.quantityText)
    }

    @Test
    fun back_goesToTheSearchThenLeavesTheFlow() = runTest(dispatcher) {
        val viewModel = selected()

        assertTrue(viewModel.onBack())
        assertEquals(AddStep.SEARCH, viewModel.state.value.step)
        assertFalse(viewModel.onBack())
    }

    @Test
    fun back_isIgnoredWhileSending() = runTest(dispatcher) {
        val viewModel = selected()
        inventory.holdAdd()
        viewModel.confirm()
        advanceUntilIdle()

        assertTrue(viewModel.onBack())

        assertEquals(AddStep.DETAILS, viewModel.state.value.step)
    }

    @Test
    fun theTypedValues_surviveProcessDeath() = runTest(dispatcher) {
        val first = viewModel()
        first.onQueryChange("eev")
        first.onManualNameChange("Mine")
        first.onManualNumberChange("1/2")
        first.onManualRarityChange("Rare")
        first.onQuantityChange("7")

        val restored = AddCardViewModel(catalog, inventory, savedState).state.value

        assertEquals("eev", restored.query)
        assertEquals("7", restored.quantityText)
        assertEquals("Mine", restored.manual.draft.name)
        assertEquals("1/2", restored.manual.draft.collectorNumber)
        assertEquals("Rare", restored.manual.draft.rarity)
    }

    // --- A card the catalog does not have ---

    // A3.8: the extension and the number are required before the verification, mock or real.
    private fun TestScope.manual(name: String = "Pikachu des Alpes") = viewModel().also {
        it.openManual()
        it.onManualNameChange(name)
        it.onManualSetChange("sv3pt5")
        it.onManualNumberChange("25")
    }

    @Test
    fun openingTheForm_proposesTheSearchWordsAsName() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onQueryChange("pika")

        viewModel.openManual()

        assertEquals(AddStep.MANUAL, viewModel.state.value.step)
        assertEquals("pika", viewModel.state.value.manual.draft.name)

        viewModel.onManualNameChange("Pikachu")
        viewModel.openManual()
        assertEquals("Pikachu", viewModel.state.value.manual.draft.name)
    }

    @Test
    fun aBlankName_isNotSentToTheCatalog() = runTest(dispatcher) {
        val viewModel = manual(name = " ")

        viewModel.submitManual()
        advanceUntilIdle()

        assertEquals(
            mapOf(LocalCardField.NAME to LocalCardError.REQUIRED),
            viewModel.state.value.manual.errors
        )
        assertTrue(catalog.verified.isEmpty())

        viewModel.onManualNameChange("x")
        assertTrue(viewModel.state.value.manual.errors.isEmpty())
    }

    @Test
    fun anAbsentVerdict_createsThePersonalCardAndGoesToTheDetails() = runTest(dispatcher) {
        val viewModel = manual()
        viewModel.onManualNumberChange("12/99")
        viewModel.onManualCategoryChange(CardCategory.TRAINER)

        viewModel.submitManual()
        advanceUntilIdle()

        val (draft, verificationId) = inventory.created.single()
        assertEquals("Pikachu des Alpes", draft.name)
        assertEquals("12/99", draft.collectorNumber)
        assertEquals(CardCategory.TRAINER, draft.category)
        assertEquals("prepared", verificationId)
        val state = viewModel.state.value
        assertEquals(AddStep.DETAILS, state.step)
        assertTrue(state.selected!!.isLocal)
        assertFalse(state.manual.isChecking)
    }

    @Test
    fun aFoundVerdict_offersTheCatalogCardsAndCreatesNothing() = runTest(dispatcher) {
        catalog.verifyResult = VerifyResult.Found(listOf(eevee))
        val viewModel = manual("Eevee")

        viewModel.submitManual()
        advanceUntilIdle()

        assertEquals(listOf(eevee), viewModel.state.value.manual.matches)
        assertEquals(AddStep.MANUAL, viewModel.state.value.step)
        assertTrue(inventory.created.isEmpty())

        viewModel.selectCard(eevee)
        assertEquals(eevee, viewModel.state.value.selected)
    }

    @Test
    fun anUnavailableCatalog_isNeverTreatedAsAbsent() = runTest(dispatcher) {
        catalog.verifyResult = VerifyResult.Unavailable
        val viewModel = manual()

        viewModel.submitManual()
        advanceUntilIdle()

        assertEquals(ManualNotice.UNAVAILABLE, viewModel.state.value.manual.notice)
        assertEquals("Pikachu des Alpes", viewModel.state.value.manual.draft.name)
        assertTrue(inventory.created.isEmpty())
        assertEquals(AddStep.MANUAL, viewModel.state.value.step)
    }

    @Test
    fun verificationProblems_keepTheForm() = runTest(dispatcher) {
        val viewModel = manual()

        fun submit() {
            viewModel.submitManual()
            advanceUntilIdle()
        }

        catalog.verifyResult =
            VerifyResult.Rejected(mapOf(LocalCardField.NAME to LocalCardError.TOO_LONG))
        submit()
        assertEquals(
            LocalCardError.TOO_LONG,
            viewModel.state.value.manual.errors[LocalCardField.NAME]
        )
        catalog.verifyResult = VerifyResult.Failed(RequestFailure.TOO_MANY_REQUESTS)
        submit()
        assertEquals(RequestFailure.TOO_MANY_REQUESTS, viewModel.state.value.manual.failure)
        assertTrue(viewModel.state.value.manual.errors.isEmpty())
        assertEquals("Pikachu des Alpes", viewModel.state.value.manual.draft.name)
        assertFalse(viewModel.state.value.manual.isChecking)
    }

    @Test
    fun creationProblems_keepTheForm() = runTest(dispatcher) {
        val viewModel = manual()

        fun submit(result: CreateCardResult) {
            inventory.createResult = result
            viewModel.submitManual()
            advanceUntilIdle()
        }

        submit(CreateCardResult.VerificationRequired)
        assertEquals(ManualNotice.VERIFICATION_EXPIRED, viewModel.state.value.manual.notice)
        submit(CreateCardResult.Rejected(mapOf(LocalCardField.RARITY to LocalCardError.TOO_LONG)))
        assertEquals(
            LocalCardError.TOO_LONG,
            viewModel.state.value.manual.errors[LocalCardField.RARITY]
        )
        assertNull(viewModel.state.value.manual.notice)
        submit(CreateCardResult.Failed(RequestFailure.SESSION_EXPIRED))
        assertEquals(RequestFailure.SESSION_EXPIRED, viewModel.state.value.manual.failure)
        assertEquals(AddStep.MANUAL, viewModel.state.value.step)
        assertEquals("Pikachu des Alpes", viewModel.state.value.manual.draft.name)
    }

    @Test
    fun repeatedTapsOnTheForm_verifyOnce() = runTest(dispatcher) {
        val viewModel = manual()
        catalog.holdVerify()

        viewModel.submitManual()
        viewModel.submitManual()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.manual.isChecking)
        catalog.answerVerify(VerifyResult.Unavailable)
        advanceUntilIdle()

        assertEquals(1, catalog.verified.size)
    }

    @Test
    fun typing_searchesLiveAfterAShortPause() = runTest(dispatcher) {
        val viewModel = viewModel()
        catalog.searches.clear()

        viewModel.onQueryChange("e")
        advanceTimeBy(100)
        viewModel.onQueryChange("ev")
        advanceTimeBy(299)
        assertTrue(catalog.searches.isEmpty())
        advanceUntilIdle()

        assertEquals(listOf("ev" to 1), catalog.searches)
    }

    @Test
    fun theSearchButton_searchesAtOnceAndReplacesThePendingLiveSearch() = runTest(dispatcher) {
        val viewModel = viewModel()
        catalog.searches.clear()

        viewModel.onQueryChange("ev")
        viewModel.search()
        advanceUntilIdle()

        assertEquals(listOf("ev" to 1), catalog.searches)
    }

    @Test
    fun theCollectorNumber_keepsOnlyDigitsAndSlash() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onManualNumberChange("1a3/1-6 5٣")

        assertEquals("13/165", viewModel.state.value.manual.draft.collectorNumber)
        assertEquals("13/165", savedState.get<String>("add_manual_number"))
    }

    @Test
    fun confirmingWithoutACard_doesNothing() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.confirm()
        advanceUntilIdle()

        assertTrue(inventory.additions.isEmpty())
    }

    @Test
    fun loadMore_isIgnoredWhileSearching() = runTest(dispatcher) {
        catalog.searchResult = SearchResult.Success(PagedResult(listOf(eevee), 1, 11))
        val viewModel = viewModel()
        catalog.holdSearch()
        viewModel.search()
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(2, catalog.searches.size)
    }

    @Test
    fun back_isIgnoredWhileTheFormIsChecking() = runTest(dispatcher) {
        val viewModel = manual()
        catalog.holdVerify()
        viewModel.submitManual()
        advanceUntilIdle()

        assertTrue(viewModel.onBack())

        assertEquals(AddStep.MANUAL, viewModel.state.value.step)
    }

    @Test
    fun aFlowStartedOnACard_opensItsDetails_andBackLeavesTheFlow() = runTest(dispatcher) {
        val viewModel = AddCardViewModel(catalog, inventory, savedState)
        val mew = card("mew", "Mew ex", finishes = listOf(Finish.HOLO))

        viewModel.startWith(mew)
        viewModel.startWith(card())

        assertEquals(AddStep.DETAILS, viewModel.state.value.step)
        assertEquals(mew, viewModel.state.value.selected)
        assertEquals(Finish.HOLO, viewModel.state.value.finish)
        assertFalse(viewModel.onBack())
        inventory.holdAdd()
        viewModel.confirm()
        advanceUntilIdle()
        // While the addition runs, back stays on the details.
        assertTrue(viewModel.onBack())
    }
}
