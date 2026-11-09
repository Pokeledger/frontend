package ca.cstjean.pokeledger.ui.binders

import ca.cstjean.pokeledger.domain.binders.BinderNameError
import ca.cstjean.pokeledger.domain.binders.BinderRules
import ca.cstjean.pokeledger.domain.binders.BindersResult
import ca.cstjean.pokeledger.domain.binders.DeleteBinderResult
import ca.cstjean.pokeledger.domain.binders.SaveBinderResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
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
class BindersViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeBinderRepository()
    private val family = summary("b1", "Famille Évoli")
    private val trade = summary("b2", "À échanger", count = 0)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.loaded(): BindersViewModel {
        repository.listResult = BindersResult.Success(listOf(family, trade))
        return BindersViewModel(repository).also {
            it.open()
            advanceUntilIdle()
        }
    }

    @Test
    fun beforeTheFirstAnswer_itIsLoading_thenTheBindersAppear() = runTest(dispatcher) {
        repository.holdList()
        val viewModel = BindersViewModel(repository)

        assertTrue(viewModel.state.value.isLoading)
        viewModel.open()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoading)

        repository.answerList(BindersResult.Success(listOf(family)))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf(family), viewModel.state.value.binders)
    }

    @Test
    fun noBinder_isAnEmptyList_notAnError() = runTest(dispatcher) {
        val viewModel = BindersViewModel(repository)
        viewModel.open()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.binders.isEmpty())
        assertFalse(viewModel.state.value.isLoading)
        assertNull(viewModel.state.value.failure)
    }

    @Test
    fun aFailureOfTheFirstRead_isKept_andRetryReadsAgain() = runTest(dispatcher) {
        repository.listResult = BindersResult.Failed(RequestFailure.NETWORK)
        val viewModel = BindersViewModel(repository)
        viewModel.open()
        advanceUntilIdle()

        assertEquals(RequestFailure.NETWORK, viewModel.state.value.failure)
        assertFalse(viewModel.state.value.isLoading)

        repository.listResult = BindersResult.Success(listOf(family))
        viewModel.refresh()
        advanceUntilIdle()

        assertNull(viewModel.state.value.failure)
        assertEquals(listOf(family), viewModel.state.value.binders)
    }

    @Test
    fun aFailureAfterALoad_keepsTheListOnScreen() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.listResult = BindersResult.Failed(RequestFailure.SERVER)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf(family, trade), viewModel.state.value.binders)
        assertEquals(RequestFailure.SERVER, viewModel.state.value.failure)
    }

    @Test
    fun opening_dropsAnOldNotice_andReadsTheListAgain() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.saveResult = SaveBinderResult.Saved(family)
        viewModel.startCreate()
        viewModel.onNameChange("Nouveau")
        viewModel.saveForm()
        advanceUntilIdle()
        assertEquals(BindersNotice.CREATED, viewModel.state.value.notice)
        val calls = repository.listCards.size

        viewModel.open()
        advanceUntilIdle()

        assertNull(viewModel.state.value.notice)
        assertEquals(calls + 1, repository.listCards.size)
    }

    @Test
    fun creating_validatesLocally_beforeAskingTheServer() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startCreate()

        viewModel.saveForm()
        assertEquals(BinderNameError.REQUIRED, viewModel.state.value.form!!.error)
        viewModel.onNameChange("x".repeat(BinderRules.NAME_MAX + 1))
        assertNull(viewModel.state.value.form!!.error)
        viewModel.saveForm()
        advanceUntilIdle()

        assertEquals(BinderNameError.TOO_LONG, viewModel.state.value.form!!.error)
        assertTrue(repository.created.isEmpty())
    }

    @Test
    fun creating_closesTheFormOnlyOnceTheServerConfirmed_andReadsTheListAgain() =
        runTest(dispatcher) {
            val viewModel = loaded()
            repository.holdSave()
            viewModel.startCreate()
            viewModel.onNameChange("  Nouveau ")
            viewModel.saveForm()
            advanceUntilIdle()

            // No success before the answer: the form is still there, busy, and nothing is announced.
            assertTrue(viewModel.state.value.form!!.isSaving)
            assertNull(viewModel.state.value.notice)
            viewModel.saveForm()
            viewModel.cancelForm()
            viewModel.onNameChange("changed while saving")
            assertTrue(viewModel.state.value.form!!.isSaving)
            assertEquals("  Nouveau ", viewModel.state.value.form!!.name)
            assertEquals(1, repository.created.size)

            repository.answerSave(SaveBinderResult.Saved(summary("b3", "Nouveau")))
            advanceUntilIdle()

            assertNull(viewModel.state.value.form)
            assertEquals(BindersNotice.CREATED, viewModel.state.value.notice)
            assertEquals(2, repository.listCards.size)
        }

    @Test
    fun aRefusalOfTheServer_keepsWhatWasTyped() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.saveResult = SaveBinderResult.Rejected(BinderNameError.TOO_LONG)
        viewModel.startCreate()
        viewModel.onNameChange("Un nom")

        viewModel.saveForm()
        advanceUntilIdle()

        val form = viewModel.state.value.form!!
        assertEquals("Un nom", form.name)
        assertEquals(BinderNameError.TOO_LONG, form.error)
        assertFalse(form.isSaving)
        assertNull(viewModel.state.value.notice)
    }

    @Test
    fun aNetworkError_keepsTheFormAndTheName_andTypingAgainClearsTheMessage() =
        runTest(dispatcher) {
            val viewModel = loaded()
            repository.saveResult = SaveBinderResult.Failed(RequestFailure.NETWORK)
            viewModel.startCreate()
            viewModel.onNameChange("Un nom")

            viewModel.saveForm()
            advanceUntilIdle()

            val form = viewModel.state.value.form!!
            assertEquals("Un nom", form.name)
            assertEquals(RequestFailure.NETWORK, form.failure)
            assertNull(viewModel.state.value.notice)

            viewModel.onNameChange("Un nom!")
            assertNull(viewModel.state.value.form!!.failure)
            repository.saveResult = SaveBinderResult.Saved(summary("b3", "Un nom!"))
            viewModel.saveForm()
            advanceUntilIdle()
            assertNull(viewModel.state.value.form)
            assertEquals(listOf("Un nom", "Un nom!"), repository.created)
        }

    @Test
    fun renaming_startsFromTheCurrentName_andAnnouncesTheRename() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.startRename(family)
        assertEquals("Famille Évoli", viewModel.state.value.form!!.name)
        assertTrue(viewModel.state.value.form!!.isRenaming)
        viewModel.onNameChange("Évoli")
        repository.saveResult = SaveBinderResult.Saved(summary("b1", "Évoli"))
        viewModel.saveForm()
        advanceUntilIdle()

        assertEquals(listOf("b1" to "Évoli"), repository.renamed)
        assertEquals(BindersNotice.RENAMED, viewModel.state.value.notice)
        assertNull(viewModel.state.value.form)
    }

    @Test
    fun renamingABinderDeletedElsewhere_closesTheForm_andReadsTheList() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startRename(family)
        repository.saveResult = SaveBinderResult.NotFound
        val calls = repository.listCards.size

        viewModel.saveForm()
        advanceUntilIdle()

        assertNull(viewModel.state.value.form)
        assertNull(viewModel.state.value.notice)
        assertEquals(calls + 1, repository.listCards.size)
    }

    @Test
    fun cancellingTheForm_closesIt() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.startCreate()

        viewModel.cancelForm()

        assertNull(viewModel.state.value.form)
        // Typing with no form open changes nothing.
        viewModel.onNameChange("x")
        assertNull(viewModel.state.value.form)
        viewModel.saveForm()
        assertTrue(repository.created.isEmpty())
    }

    @Test
    fun deleting_asksFirst_andNothingIsDeletedBeforeTheConfirmation() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.askDelete(family)
        assertEquals(family, viewModel.state.value.pendingDelete)
        assertTrue(repository.deleted.isEmpty())
        viewModel.cancelDelete()

        assertNull(viewModel.state.value.pendingDelete)
        assertTrue(repository.deleted.isEmpty())
    }

    @Test
    fun confirmingTheDeletion_announcesItOnlyOnceTheServerAnswered() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.holdDelete()
        viewModel.askDelete(family)

        viewModel.confirmDelete()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isDeleting)
        assertNull(viewModel.state.value.notice)
        viewModel.confirmDelete()
        viewModel.askDelete(trade)
        viewModel.cancelDelete()
        assertEquals(listOf("b1"), repository.deleted)
        assertEquals(family, viewModel.state.value.pendingDelete)

        repository.answerDelete(DeleteBinderResult.Deleted)
        advanceUntilIdle()

        assertNull(viewModel.state.value.pendingDelete)
        assertFalse(viewModel.state.value.isDeleting)
        assertEquals(BindersNotice.DELETED, viewModel.state.value.notice)
    }

    @Test
    fun aFailedDeletion_keepsTheDialog_andAllowsAnotherTry() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.deleteResult = DeleteBinderResult.Failed(RequestFailure.SERVER)
        viewModel.askDelete(family)

        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals(family, viewModel.state.value.pendingDelete)
        assertEquals(RequestFailure.SERVER, viewModel.state.value.deleteFailure)
        assertNull(viewModel.state.value.notice)

        repository.deleteResult = DeleteBinderResult.Deleted
        viewModel.confirmDelete()
        advanceUntilIdle()
        assertNull(viewModel.state.value.pendingDelete)
        assertEquals(BindersNotice.DELETED, viewModel.state.value.notice)
    }

    @Test
    fun aBinderAlreadyGone_countsAsDeleted() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.deleteResult = DeleteBinderResult.NotFound
        viewModel.askDelete(family)

        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals(BindersNotice.DELETED, viewModel.state.value.notice)
        viewModel.confirmDelete() // nothing pending any more
        assertEquals(1, repository.deleted.size)
    }

    @Test
    fun theNotice_canBeDismissed() = runTest(dispatcher) {
        val viewModel = loaded()
        repository.deleteResult = DeleteBinderResult.Deleted
        viewModel.askDelete(family)
        viewModel.confirmDelete()
        advanceUntilIdle()

        viewModel.dismissNotice()

        assertNull(viewModel.state.value.notice)
    }
}
