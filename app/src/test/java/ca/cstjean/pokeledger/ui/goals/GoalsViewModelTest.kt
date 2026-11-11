package ca.cstjean.pokeledger.ui.goals

import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.DeleteGoalResult
import ca.cstjean.pokeledger.domain.goals.GoalsResult
import ca.cstjean.pokeledger.domain.goals.MissingCard
import ca.cstjean.pokeledger.domain.goals.MissingResult
import ca.cstjean.pokeledger.domain.goals.Priority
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
class GoalsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeGoalRepository()
    private val wishlist = summary("g1", "Ma wishlist")
    private val set = summary("g2", "Compléter 151", setName = "151", count = 7)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.loaded(): GoalsViewModel {
        repository.listResult = GoalsResult.Success(listOf(wishlist, set))
        return GoalsViewModel(repository).also {
            it.refresh()
            advanceUntilIdle()
        }
    }

    @Test
    fun beforeTheFirstAnswer_itIsLoading_thenTheGoalsAppear() = runTest(dispatcher) {
        repository.holdList()
        val viewModel = GoalsViewModel(repository)

        assertTrue(viewModel.state.value.isLoading)
        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoading)

        repository.answerList(GoalsResult.Success(listOf(wishlist)))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf(wishlist), viewModel.state.value.goals)
    }

    @Test
    fun eachRefresh_readsTheMissingCardsToo_andTheirFailureIsKeptApart() = runTest(dispatcher) {
        val missing = listOf(MissingCard(card(), 1, Priority.HIGH))
        repository.missingResult = MissingResult.Success(missing)
        val viewModel = loaded()
        assertEquals(missing, viewModel.state.value.missing)

        repository.missingResult = MissingResult.Failed(RequestFailure.SERVER)
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(RequestFailure.SERVER, viewModel.state.value.missingFailure)
        assertNull(viewModel.state.value.failure)
        assertEquals(2, viewModel.state.value.goals.size)
        assertEquals(2, repository.missingCalls)
    }

    @Test
    fun noGoal_isTheEmptyState_notAnError() = runTest(dispatcher) {
        val viewModel = GoalsViewModel(repository).also {
            it.refresh()
            advanceUntilIdle()
        }

        assertTrue(viewModel.state.value.goals.isEmpty())
        assertFalse(viewModel.state.value.isLoading)
        assertNull(viewModel.state.value.failure)
    }

    @Test
    fun aFailure_isAnErrorState_andARetryRecovers() = runTest(dispatcher) {
        repository.listResult = GoalsResult.Failed(RequestFailure.NETWORK)
        val viewModel = GoalsViewModel(repository).also {
            it.refresh()
            advanceUntilIdle()
        }

        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertTrue(viewModel.state.value.goals.isEmpty())

        repository.listResult = GoalsResult.Success(listOf(wishlist))
        viewModel.refresh()
        advanceUntilIdle()

        assertNull(viewModel.state.value.failure)
        assertEquals(listOf(wishlist), viewModel.state.value.goals)
    }

    @Test
    fun aFailedRefresh_keepsTheGoalsOnScreen() = runTest(dispatcher) {
        val viewModel = loaded()

        repository.listResult = GoalsResult.Failed(RequestFailure.SERVER)
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf(wishlist, set), viewModel.state.value.goals)
        assertEquals(RequestFailure.SERVER, viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun aSaveConfirmedByTheServer_isAnnounced_andTheListReadAgain() = runTest(dispatcher) {
        val viewModel = loaded()
        val before = repository.listCalls

        viewModel.open(afterSave = true)
        advanceUntilIdle()

        assertEquals(GoalsNotice.SAVED, viewModel.state.value.notice)
        assertEquals(before + 1, repository.listCalls)
        viewModel.dismissNotice()
        assertNull(viewModel.state.value.notice)
    }

    @Test
    fun twoSavesInARow_eachRestartTheNoticeTimer() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.open(afterSave = true)
        val first = viewModel.state.value.noticeCount
        viewModel.open(afterSave = true)

        assertTrue(viewModel.state.value.noticeCount > first)
    }

    @Test
    fun openingTheListAgain_dropsAnOldNotice() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.open(afterSave = true)
        advanceUntilIdle()

        viewModel.open(afterSave = false)
        advanceUntilIdle()

        assertNull(viewModel.state.value.notice)
    }

    @Test
    fun deleting_asksFirst_andCancellingChangesNothing() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.askDelete(wishlist)
        assertEquals(wishlist, viewModel.state.value.pendingDelete)
        viewModel.cancelDelete()

        assertNull(viewModel.state.value.pendingDelete)
        assertTrue(repository.deleted.isEmpty())
        assertEquals(2, viewModel.state.value.goals.size)
    }

    @Test
    fun aConfirmedDeletion_isAnnouncedOnlyOnceTheServerAnswered() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdDelete()
        viewModel.askDelete(wishlist)

        viewModel.confirmDelete()
        advanceUntilIdle()
        // Waiting for the server: no success is shown yet, and the goal is still listed.
        assertTrue(viewModel.state.value.isDeleting)
        assertNull(viewModel.state.value.notice)
        assertEquals(2, viewModel.state.value.goals.size)

        repository.listResult = GoalsResult.Success(listOf(set))
        repository.answerDelete(DeleteGoalResult.Deleted)
        advanceUntilIdle()

        assertEquals(listOf("g1"), repository.deleted)
        assertEquals(GoalsNotice.DELETED, viewModel.state.value.notice)
        assertNull(viewModel.state.value.pendingDelete)
        assertFalse(viewModel.state.value.isDeleting)
        assertEquals(listOf(set), viewModel.state.value.goals)
    }

    @Test
    fun aGoalAlreadyGone_countsAsDeleted() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.deleteResult = DeleteGoalResult.NotFound
        viewModel.askDelete(wishlist)

        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals(GoalsNotice.DELETED, viewModel.state.value.notice)
        assertNull(viewModel.state.value.pendingDelete)
    }

    @Test
    fun aFailedDeletion_keepsTheDialogAndShowsNoSuccess() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.deleteResult = DeleteGoalResult.Failed(RequestFailure.NETWORK)
        viewModel.askDelete(wishlist)

        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals(wishlist, viewModel.state.value.pendingDelete)
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.deleteFailure)
        assertNull(viewModel.state.value.notice)
        assertFalse(viewModel.state.value.isDeleting)
        assertEquals(2, viewModel.state.value.goals.size)
    }

    @Test
    fun whileDeleting_otherTapsAreIgnored() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdDelete()
        viewModel.askDelete(wishlist)
        viewModel.confirmDelete()
        advanceUntilIdle()

        viewModel.confirmDelete()
        viewModel.cancelDelete()
        viewModel.askDelete(set)
        advanceUntilIdle()

        assertEquals(wishlist, viewModel.state.value.pendingDelete)
        assertEquals(listOf("g1"), repository.deleted)
        repository.answerDelete(DeleteGoalResult.Deleted)
        advanceUntilIdle()
    }

    @Test
    fun confirmingWithoutAskingFirst_doesNothing() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.confirmDelete()
        advanceUntilIdle()

        assertTrue(repository.deleted.isEmpty())
    }

    @Test
    fun aPull_readsAgain_keepsTheGoalsOnScreen_andStopsRefreshing() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdList()

        viewModel.pullToRefresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isRefreshing)
        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf(wishlist, set), viewModel.state.value.goals)

        val updated = summary("g1", "Ma wishlist", count = 3, completed = 3)
        repository.answerList(GoalsResult.Success(listOf(updated, set)))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isRefreshing)
        assertEquals(listOf(updated, set), viewModel.state.value.goals)
    }

    @Test
    fun aPullWhileOneRuns_isIgnored_andAFailedPullKeepsTheGoals() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdList()
        viewModel.pullToRefresh()
        advanceUntilIdle()
        val calls = repository.listCalls

        viewModel.pullToRefresh()
        advanceUntilIdle()
        assertEquals(calls, repository.listCalls)

        repository.answerList(GoalsResult.Failed(RequestFailure.NETWORK))
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isRefreshing)
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertEquals(listOf(wishlist, set), viewModel.state.value.goals)
    }
}
