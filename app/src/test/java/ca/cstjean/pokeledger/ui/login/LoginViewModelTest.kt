package ca.cstjean.pokeledger.ui.login

import androidx.lifecycle.SavedStateHandle
import ca.cstjean.pokeledger.domain.auth.FakeSessionStore
import ca.cstjean.pokeledger.domain.auth.LoginResult
import ca.cstjean.pokeledger.domain.auth.MutableClock
import ca.cstjean.pokeledger.domain.auth.SessionManager
import ca.cstjean.pokeledger.domain.auth.SessionState
import ca.cstjean.pokeledger.domain.auth.testSession
import ca.cstjean.pokeledger.domain.auth.testUser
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
class LoginViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeAuthRepository()
    private val store = FakeSessionStore()
    private val sessions = SessionManager(store, repository, MutableClock(), dispatcher)
    private val savedState = SavedStateHandle()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = LoginViewModel(repository, sessions, savedState)

    private fun LoginViewModel.fill() {
        onIdentifierChange("ash@example.com")
        onPasswordChange("Pikachu25")
    }

    @Test
    fun emptyForm_showsBothRequiredErrors_withoutCallingTheApi() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.submit()
        advanceUntilIdle()

        assertEquals(
            setOf(LoginField.IDENTIFIER, LoginField.PASSWORD),
            viewModel.state.value.missing
        )
        assertTrue(repository.logins.isEmpty())
        assertFalse(viewModel.state.value.isSubmitting)
    }

    @Test
    fun blankIdentifier_isMissing_butAPasswordOfSpacesIsSent() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onIdentifierChange("   ")
        viewModel.onPasswordChange("   ")

        viewModel.submit()
        advanceUntilIdle()

        assertEquals(setOf(LoginField.IDENTIFIER), viewModel.state.value.missing)
        assertTrue(repository.logins.isEmpty())

        viewModel.onIdentifierChange("ash")
        viewModel.submit()
        advanceUntilIdle()

        assertEquals("   ", repository.logins.single().password)
    }

    @Test
    fun editingAField_clearsOnlyItsError() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.submit()

        viewModel.onIdentifierChange("a")

        assertEquals(setOf(LoginField.PASSWORD), viewModel.state.value.missing)
    }

    @Test
    fun submitting_showsLoading_andIgnoresRepeatedTaps() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.fill()

        viewModel.submit()
        viewModel.submit()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isSubmitting)
        assertEquals(1, repository.logins.size)
    }

    @Test
    fun success_startsTheSession_andForgetsThePassword() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.fill()
        viewModel.submit()
        advanceUntilIdle()

        repository.answerLogin(LoginResult.Success(testSession()))
        advanceUntilIdle()

        assertEquals(SessionState.SignedIn(testUser), sessions.state.value)
        assertEquals("token-1", store.saved?.session?.token)
        assertEquals("", viewModel.state.value.password)
        assertFalse(viewModel.state.value.isSubmitting)
    }

    @Test
    fun everyFailure_isShown_andLeavesNoSession() = runTest(dispatcher) {
        val expected = mapOf(
            LoginResult.InvalidCredentials to LoginFailure.INVALID_CREDENTIALS,
            LoginResult.TooManyRequests to LoginFailure.TOO_MANY_REQUESTS,
            LoginResult.NetworkError to LoginFailure.NETWORK,
            LoginResult.ServerError to LoginFailure.SERVER
        )
        expected.forEach { (result, failure) ->
            val viewModel = viewModel()
            viewModel.fill()
            viewModel.submit()
            advanceUntilIdle()

            repository.answerLogin(result)
            advanceUntilIdle()

            assertEquals(failure, viewModel.state.value.failure)
            assertFalse(viewModel.state.value.isSubmitting)
            // What the user typed is kept so a typo can be fixed.
            assertEquals("Pikachu25", viewModel.state.value.password)
        }
        assertNull(store.saved)
        assertEquals(SessionState.Restoring, sessions.state.value)
    }

    @Test
    fun typing_clearsTheFailure() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.fill()
        viewModel.submit()
        advanceUntilIdle()
        repository.answerLogin(LoginResult.InvalidCredentials)
        advanceUntilIdle()

        viewModel.onPasswordChange("Pikachu26")

        assertNull(viewModel.state.value.failure)
    }

    @Test
    fun passwordVisibility_toggles() {
        val viewModel = viewModel()

        viewModel.onTogglePasswordVisibility()
        assertTrue(viewModel.state.value.passwordVisible)

        viewModel.onTogglePasswordVisibility()
        assertFalse(viewModel.state.value.passwordVisible)
    }

    @Test
    fun onlyTheIdentifierSurvivesProcessDeath() {
        viewModel().fill()

        val restored = viewModel()

        assertEquals("ash@example.com", restored.state.value.identifier)
        assertEquals("", restored.state.value.password)
    }

    @Test
    fun prefill_neverOverwritesWhatTheUserTyped() {
        val viewModel = viewModel()

        viewModel.prefill("new@example.com")
        assertEquals("new@example.com", viewModel.state.value.identifier)

        viewModel.prefill("other@example.com")
        assertEquals("new@example.com", viewModel.state.value.identifier)
    }
}
