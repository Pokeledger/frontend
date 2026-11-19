package ca.cstjean.pokeledger.ui.login

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.PasswordRecoveryRepository
import ca.cstjean.pokeledger.domain.auth.PasswordResetForm
import ca.cstjean.pokeledger.domain.auth.RecoveryResult
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

class FakeRecoveryRepository : PasswordRecoveryRepository {
    val requests = mutableListOf<String>()
    val resets = mutableListOf<PasswordResetForm>()
    var requested = CompletableDeferred<RecoveryResult>()
    var reset = CompletableDeferred<RecoveryResult>()

    override suspend fun requestCode(email: String): RecoveryResult {
        requests += email
        return requested.await()
    }

    override suspend fun resetPassword(form: PasswordResetForm): RecoveryResult {
        resets += form
        return reset.await()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ForgotPasswordViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeRecoveryRepository()
    private val saved = SavedStateHandle()
    private lateinit var model: ForgotPasswordViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        model = ForgotPasswordViewModel(repository, saved)
    }

    @After
    fun tearDown() {
        model.clear()
        Dispatchers.resetMain()
    }

    private fun fill() {
        model.onCodeChange("123456")
        model.onFieldChange(RegistrationField.PASSWORD, "NewPassword25")
        model.onFieldChange(RegistrationField.PASSWORD_CONFIRMATION, "NewPassword25")
    }

    private suspend fun request() {
        model.onFieldChange(RegistrationField.EMAIL, "ash@pokeledger.test")
        repository.requested.complete(RecoveryResult.Success)
        model.submit()
    }

    @Test
    fun validatesEmailAndBlocksRepeatedRequests() = runTest(dispatcher) {
        model.onFieldChange(RegistrationField.EMAIL, "invalid")
        model.submit()
        assertEquals(FieldError.INVALID_FORMAT, model.state.value.errors[RegistrationField.EMAIL])
        assertTrue(repository.requests.isEmpty())
        model.onFieldChange(RegistrationField.EMAIL, "ash@pokeledger.test")
        model.submit()
        model.submit()
        model.onFieldChange(RegistrationField.EMAIL, "other@pokeledger.test")
        advanceUntilIdle()
        assertEquals(listOf("ash@pokeledger.test"), repository.requests)
        assertTrue(model.state.value.isSubmitting)
        assertEquals("ash@pokeledger.test", model.state.value.email)
        repository.requested.complete(RecoveryResult.Success)
        advanceUntilIdle()
        assertEquals(RecoveryStep.RESET, model.state.value.step)
    }

    @Test
    fun validatesCodePasswordAndConfirmation_beforeResetting() = runTest(dispatcher) {
        request()
        advanceUntilIdle()
        model.onCodeChange("１２３４５６")
        model.onFieldChange(RegistrationField.PASSWORD, "short")
        model.onFieldChange(RegistrationField.PASSWORD_CONFIRMATION, "different")
        model.submit()
        assertEquals(FieldError.INVALID_FORMAT, model.state.value.codeError)
        assertEquals(FieldError.TOO_SHORT, model.state.value.errors[RegistrationField.PASSWORD])
        assertEquals(
            FieldError.MISMATCH,
            model.state.value.errors[RegistrationField.PASSWORD_CONFIRMATION]
        )
        assertTrue(repository.resets.isEmpty())
        fill()
        model.submit()
        model.submit()
        advanceUntilIdle()
        assertEquals(1, repository.resets.size)
        assertTrue(model.state.value.isSubmitting)
        repository.reset.complete(RecoveryResult.Success)
        advanceUntilIdle()
        assertEquals(RecoveryStep.SUCCESS, model.state.value.step)
        assertEquals("", model.state.value.password)
        assertEquals("", model.state.value.confirmation)
        assertEquals("", model.state.value.code)
        model.submit()
        assertEquals(1, repository.resets.size)
    }

    @Test
    fun failedResetKeepsInputAndAllowsRetry_andResend() = runTest(dispatcher) {
        request()
        advanceUntilIdle()
        fill()
        model.submit()
        repository.reset.complete(RecoveryResult.ExpiredCode)
        advanceUntilIdle()
        assertEquals(RecoveryResult.ExpiredCode, model.state.value.failure)
        assertEquals("NewPassword25", model.state.value.password)
        assertFalse(model.state.value.isSubmitting)
        repository.requested = CompletableDeferred()
        model.requestCode()
        model.requestCode()
        advanceUntilIdle()
        assertEquals(2, repository.requests.size)
        repository.requested.complete(RecoveryResult.Success)
        advanceUntilIdle()
        assertNull(model.state.value.failure)
        assertEquals("", model.state.value.code)
        model.onCodeChange("654321")
        repository.reset = CompletableDeferred()
        model.submit()
        repository.reset.complete(RecoveryResult.InvalidPassword(FieldError.INVALID_CHARACTERS))
        advanceUntilIdle()
        assertEquals(
            FieldError.INVALID_CHARACTERS,
            model.state.value.errors[RegistrationField.PASSWORD]
        )
        repository.reset = CompletableDeferred()
        model.submit()
        repository.reset.complete(RecoveryResult.InvalidCodeField(FieldError.INVALID_FORMAT))
        advanceUntilIdle()
        assertEquals(FieldError.INVALID_FORMAT, model.state.value.codeError)
        assertNull(model.state.value.failure)
        assertFalse(model.state.value.isSubmitting)
    }

    @Test
    fun requestFailureStaysOnFirstStep_andCanRetry() = runTest(dispatcher) {
        model.onFieldChange(RegistrationField.EMAIL, "ash@pokeledger.test")
        model.submit()
        repository.requested.complete(RecoveryResult.NetworkError)
        advanceUntilIdle()
        assertEquals(RecoveryStep.REQUEST, model.state.value.step)
        assertEquals(RecoveryResult.NetworkError, model.state.value.failure)
        repository.requested = CompletableDeferred()
        model.submit()
        repository.requested.complete(RecoveryResult.Success)
        advanceUntilIdle()
        assertEquals(RecoveryStep.RESET, model.state.value.step)
    }

    @Test
    fun incompleteResetIsNotSent_andTheRequestedEmailCannotChange() = runTest(dispatcher) {
        request()
        advanceUntilIdle()
        model.onFieldChange(RegistrationField.EMAIL, "other@pokeledger.test")
        model.submit()
        assertEquals("ash@pokeledger.test", model.state.value.email)
        assertEquals(FieldError.REQUIRED, model.state.value.codeError)
        assertEquals(
            mapOf(
                RegistrationField.PASSWORD to FieldError.REQUIRED,
                RegistrationField.PASSWORD_CONFIRMATION to FieldError.REQUIRED
            ),
            model.state.value.errors
        )
        assertTrue(repository.resets.isEmpty())
        assertThrows(IllegalStateException::class.java) {
            model.onFieldChange(RegistrationField.USERNAME, "not-a-recovery-field")
        }
    }

    @Test
    fun processDeathRestoresOnlyEmailAndStep_andLeavingErasesSecrets() = runTest(dispatcher) {
        request()
        advanceUntilIdle()
        fill()
        val logged = model.state.value.toString()
        assertFalse(logged.contains("123456"))
        assertFalse(logged.contains("NewPassword25"))
        val restored = ForgotPasswordViewModel(repository, saved)
        assertEquals(RecoveryStep.RESET, restored.state.value.step)
        assertEquals("ash@pokeledger.test", restored.state.value.email)
        assertEquals("", restored.state.value.code)
        assertEquals("", restored.state.value.password)
        assertEquals("", restored.state.value.confirmation)
        model.togglePasswordVisibility()
        assertTrue(model.state.value.passwordVisible)
        model.changeEmail()
        assertEquals(RecoveryStep.REQUEST, model.state.value.step)
        assertEquals("", model.state.value.password)
        model.submit()
        advanceUntilIdle()
        model.clear()
        advanceUntilIdle()
        assertEquals(ForgotPasswordUiState(), model.state.value)
        assertTrue(saved.keys().isEmpty())
    }
}
