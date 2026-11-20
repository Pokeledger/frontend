package ca.cstjean.pokeledger.ui.register

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.auth.Account
import ca.cstjean.pokeledger.domain.auth.FakeSessionStore
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.LoginForm
import ca.cstjean.pokeledger.domain.auth.LoginResult
import ca.cstjean.pokeledger.domain.auth.MutableClock
import ca.cstjean.pokeledger.domain.auth.RegisterResult
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.domain.auth.Session
import ca.cstjean.pokeledger.domain.auth.SessionManager
import ca.cstjean.pokeledger.domain.auth.SessionState
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.auth.UserRole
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
import org.junit.runner.RunWith

// Robolectric provides android.icu, used by RegistrationRules to recognize emoji.
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class RegisterViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeAuthRepository()
    private val savedState = SavedStateHandle()
    private val account = Account("6f1c", "ash@example.com", "ash_ketchum")
    private val store = FakeSessionStore()
    private val sessions = SessionManager(store, repository, MutableClock(), dispatcher)
    private val session = Session(
        token = "t1",
        expiresAt = "2027-01-30T12:00:00.000Z",
        user = SessionUser("6f1c", "ash_ketchum", UserRole.USER)
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = RegisterViewModel(repository, sessions, savedState)

    private fun RegisterViewModel.fillValidForm() {
        onEmailChange("ash@example.com")
        onUsernameChange("ash_ketchum")
        onPasswordChange("Pikachu25")
        onPasswordConfirmationChange("Pikachu25")
    }

    @Test
    fun invalidForm_showsErrorsWithoutCallingTheApi() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onEmailChange("ash@")

        viewModel.submit()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(repository.forms.isEmpty())
        assertFalse(state.isSubmitting)
        assertEquals(FieldError.INVALID_FORMAT, state.fieldErrors[RegistrationField.EMAIL])
        assertEquals(FieldError.REQUIRED, state.fieldErrors[RegistrationField.USERNAME])
        assertEquals("ash@", state.email)
    }

    @Test
    fun editingAField_clearsOnlyItsError() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.submit()

        viewModel.onUsernameChange("a")
        viewModel.onPasswordChange("p")
        viewModel.onPasswordConfirmationChange("p")

        assertEquals(setOf(RegistrationField.EMAIL), viewModel.state.value.fieldErrors.keys)
    }

    @Test
    fun changingThePassword_clearsTheMismatchOnTheConfirmation() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.fillValidForm()
        viewModel.onPasswordConfirmationChange("Pikachu26")
        viewModel.submit()
        assertEquals(
            FieldError.MISMATCH,
            viewModel.state.value.fieldErrors[RegistrationField.PASSWORD_CONFIRMATION]
        )

        viewModel.onPasswordChange("Pikachu26")

        assertTrue(viewModel.state.value.fieldErrors.isEmpty())
    }

    @Test
    fun changingThePassword_keepsOtherConfirmationErrors() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.submit()

        viewModel.onPasswordChange("Pikachu25")

        assertEquals(
            FieldError.REQUIRED,
            viewModel.state.value.fieldErrors[RegistrationField.PASSWORD_CONFIRMATION]
        )
    }

    @Test
    fun validForm_showsLoadingAndIgnoresRepeatedSubmits() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.fillValidForm()

        viewModel.submit()
        viewModel.submit()
        advanceUntilIdle()
        viewModel.submit()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isSubmitting)
        assertEquals(1, repository.forms.size)
        assertEquals("ash@example.com", repository.forms.single().email)
    }

    @Test
    fun success_showsAccountAndForgetsPasswords() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.fillValidForm()
        viewModel.submit()
        advanceUntilIdle()

        repository.answer(RegisterResult.Success(account))
        advanceUntilIdle()
        repository.answerLogin(LoginResult.NetworkError)
        advanceUntilIdle()
        viewModel.submit()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(account, state.account)
        assertFalse(sessions.state.value is SessionState.SignedIn)
        assertFalse(state.isSubmitting)
        assertEquals("", state.password)
        assertEquals("", state.passwordConfirmation)
        assertEquals(1, repository.forms.size)
    }

    @Test
    fun success_signsTheNewAccountIn_withWhatWasTyped() = runTest(dispatcher) {
        sessions.restore()
        val viewModel = viewModel()
        viewModel.fillValidForm()
        viewModel.submit()
        advanceUntilIdle()

        repository.answer(RegisterResult.Success(account))
        advanceUntilIdle()
        // Still busy until the session is opened: the form cannot be sent twice.
        assertTrue(viewModel.state.value.isSubmitting)
        repository.answerLogin(LoginResult.Success(session))
        advanceUntilIdle()

        assertEquals(LoginForm("ash@example.com", "Pikachu25"), repository.logins.single())
        assertEquals(SessionState.SignedIn(session.user), sessions.state.value)
        assertEquals(session, store.saved?.session)
        assertEquals("", viewModel.state.value.password)
    }

    @Test
    fun alreadyUsed_showsFieldErrorAndKeepsValues() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.fillValidForm()
        viewModel.submit()
        advanceUntilIdle()

        repository.answer(
            RegisterResult.Rejected(mapOf(RegistrationField.USERNAME to FieldError.ALREADY_USED))
        )
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(
            mapOf(RegistrationField.USERNAME to FieldError.ALREADY_USED),
            state.fieldErrors
        )
        assertEquals("ash@example.com", state.email)
        assertEquals("ash_ketchum", state.username)
        assertFalse(state.isSubmitting)
        assertNull(state.account)
    }

    @Test
    fun networkError_showsFailureAndAllowsRetry() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.fillValidForm()
        viewModel.submit()
        advanceUntilIdle()

        repository.answer(RegisterResult.NetworkError)
        advanceUntilIdle()
        assertEquals(RegisterFailure.NETWORK, viewModel.state.value.failure)
        assertEquals("Pikachu25", viewModel.state.value.password)

        viewModel.onEmailChange("ash@example.org")
        assertNull(viewModel.state.value.failure)

        viewModel.submit()
        advanceUntilIdle()
        assertNull(viewModel.state.value.failure)
        assertEquals(2, repository.forms.size)
    }

    @Test
    fun serverError_showsFailure() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.fillValidForm()
        viewModel.submit()
        advanceUntilIdle()

        repository.answer(RegisterResult.ServerError)
        advanceUntilIdle()

        assertEquals(RegisterFailure.SERVER, viewModel.state.value.failure)
    }

    @Test
    fun tooManyRequests_showsFailure() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.fillValidForm()
        viewModel.submit()
        advanceUntilIdle()

        repository.answer(RegisterResult.TooManyRequests)
        advanceUntilIdle()

        assertEquals(RegisterFailure.TOO_MANY_REQUESTS, viewModel.state.value.failure)
        assertEquals(1, repository.forms.size)
    }

    @Test
    fun savedState_restoresOnlyNonSensitiveValues() = runTest(dispatcher) {
        viewModel().fillValidForm()

        val restored = viewModel().state.value

        assertEquals("ash@example.com", restored.email)
        assertEquals("ash_ketchum", restored.username)
        assertEquals("", restored.password)
        assertEquals("", restored.passwordConfirmation)
        assertEquals(setOf("register_email", "register_username"), savedState.keys())
    }

    @Test
    fun createdAccount_survivesProcessDeath() = runTest(dispatcher) {
        val first = viewModel()
        first.fillValidForm()
        first.submit()
        advanceUntilIdle()
        repository.answer(RegisterResult.Success(account))
        advanceUntilIdle()
        repository.answerLogin(LoginResult.InvalidCredentials)
        advanceUntilIdle()

        val restored = viewModel()
        restored.submit()
        advanceUntilIdle()

        assertEquals(account, restored.state.value.account)
        assertEquals(1, repository.forms.size)
        assertFalse(savedState.keys().any { it.contains("password") })
    }

    @Test
    fun partialAccountState_isIgnored() = runTest(dispatcher) {
        savedState["register_account_id"] = "6f1c"

        assertNull(viewModel().state.value.account)

        savedState["register_account_email"] = "ash@example.com"

        assertNull(viewModel().state.value.account)
    }

    @Test
    fun togglePasswordVisibility() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onTogglePasswordVisibility()
        assertTrue(viewModel.state.value.passwordVisible)
        viewModel.onTogglePasswordVisibility()
        assertFalse(viewModel.state.value.passwordVisible)
    }
}
