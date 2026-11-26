package ca.cstjean.pokeledger.ui.more

import ca.cstjean.pokeledger.domain.auth.DeleteAccountResult
import ca.cstjean.pokeledger.domain.auth.FakeSessionStore
import ca.cstjean.pokeledger.domain.auth.MutableClock
import ca.cstjean.pokeledger.domain.auth.SessionManager
import ca.cstjean.pokeledger.domain.auth.testSession
import ca.cstjean.pokeledger.ui.register.FakeAuthRepository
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
class DeleteAccountViewModelTest {
    private val repository = FakeAuthRepository()
    private val session = SessionManager(FakeSessionStore(), repository, MutableClock())

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun anEmptyPasswordIsRefusedWithoutAsking() = runTest {
        val viewModel = DeleteAccountViewModel(session)

        viewModel.delete()

        assertEquals(DeleteAccountProblem.EMPTY_PASSWORD, viewModel.state.value.problem)
        assertTrue(repository.deletions.isEmpty())
    }

    @Test
    fun aWrongPasswordIsShownAndTheSessionStays() = runTest {
        session.start(testSession())
        repository.deleteResult = DeleteAccountResult.WrongPassword
        val viewModel = DeleteAccountViewModel(session)

        viewModel.onPasswordChange("bad")
        viewModel.delete()
        advanceUntilIdle()

        assertEquals(DeleteAccountProblem.WRONG_PASSWORD, viewModel.state.value.problem)
        assertFalse(viewModel.state.value.isDeleting)
        assertEquals("token-1", session.token)
    }

    @Test
    fun aDeletedAccountSignsOut() = runTest {
        session.start(testSession())
        val viewModel = DeleteAccountViewModel(session)

        viewModel.onPasswordChange("secret")
        viewModel.delete()
        advanceUntilIdle()

        assertNull(viewModel.state.value.problem)
        assertNull(session.token)
    }

    @Test
    fun leavingForgetsThePassword() = runTest {
        val viewModel = DeleteAccountViewModel(session)
        viewModel.onPasswordChange("secret")

        viewModel.reset()

        assertEquals("", viewModel.state.value.password)
    }
}
