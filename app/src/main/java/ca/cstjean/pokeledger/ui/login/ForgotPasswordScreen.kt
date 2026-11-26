package ca.cstjean.pokeledger.ui.login

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.domain.auth.RegistrationRules
import ca.cstjean.pokeledger.ui.common.BusyLabel
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.register.errorMessage
import ca.cstjean.pokeledger.ui.register.lengthLimits
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

@Composable
fun ForgotPasswordRoute(
    onBack: () -> Unit,
    onRecovered: (String) -> Unit,
    viewModel: ForgotPasswordViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val leave = {
        val email = state.email
        val recovered = state.step == RecoveryStep.SUCCESS
        viewModel.clear()
        if (recovered) onRecovered(email) else onBack()
    }
    BackHandler(onBack = leave)
    ForgotPasswordScreen(
        state,
        RecoveryActions(
            email = { viewModel.onFieldChange(RegistrationField.EMAIL, it) },
            code = viewModel::onCodeChange,
            password = { viewModel.onFieldChange(RegistrationField.PASSWORD, it) },
            confirmation = { viewModel.onFieldChange(RegistrationField.PASSWORD_CONFIRMATION, it) },
            toggle = viewModel::togglePasswordVisibility,
            submit = viewModel::submit,
            resend = viewModel::requestCode,
            changeEmail = viewModel::changeEmail,
            back = leave,
            recovered = leave
        )
    )
}

data class RecoveryActions(
    val email: (String) -> Unit = {},
    val code: (String) -> Unit = {},
    val password: (String) -> Unit = {},
    val confirmation: (String) -> Unit = {},
    val toggle: () -> Unit = {},
    val submit: () -> Unit = {},
    val resend: () -> Unit = {},
    val changeEmail: () -> Unit = {},
    val back: () -> Unit = {},
    val recovered: () -> Unit = {}
)

@Composable
fun ForgotPasswordScreen(
    state: ForgotPasswordUiState,
    actions: RecoveryActions,
    modifier: Modifier = Modifier
) {
    val step = when (state.step) {
        RecoveryStep.REQUEST -> 1
        RecoveryStep.RESET -> 2
        RecoveryStep.SUCCESS -> null
    }
    val subtitle = when (state.step) {
        RecoveryStep.REQUEST -> R.string.forgot_message
        RecoveryStep.RESET -> R.string.forgot_neutral
        RecoveryStep.SUCCESS -> null
    }
    AuthScaffold(
        heading = AuthHeading(
            title = stringResource(R.string.forgot_title),
            subtitle = subtitle?.let { stringResource(it) },
            overline = step?.let { stringResource(R.string.forgot_step, it, RECOVERY_STEPS) }
        ),
        modifier = modifier,
        footer = {
            AuthLink(
                text = stringResource(R.string.forgot_back),
                onClick = actions.back,
                modifier = Modifier.testTag(ForgotPasswordTags.BACK)
            )
        }
    ) {
        if (BuildConfig.MOCK_RECOVERY && !BuildConfig.MOCK_AUTH) {
            AuthNotice(
                stringResource(R.string.recovery_demo_notice),
                RECOVERY_DEMO_TAG,
                isError = false
            )
        }
        when (state.step) {
            RecoveryStep.REQUEST -> RequestForm(state, actions)

            RecoveryStep.RESET -> ResetForm(state, actions)

            // SUCCESS: `else` rather than the value, so no unreachable branch is generated.
            else -> {
                AuthNotice(
                    stringResource(R.string.forgot_success),
                    ForgotPasswordTags.SUCCESS,
                    isError = false
                )
                PrimaryPill(
                    onClick = actions.recovered,
                    modifier = Modifier.fillMaxWidth().testTag(ForgotPasswordTags.CONTINUE)
                ) { Text(stringResource(R.string.login_submit)) }
            }
        }
    }
}

private const val RECOVERY_STEPS = 2
private const val RECOVERY_DEMO_TAG = "forgot_demo_notice"

@Composable
private fun RequestForm(state: ForgotPasswordUiState, actions: RecoveryActions) {
    RecoveryField(
        value = state.email,
        onChange = actions.email,
        spec = AuthFieldSpec(
            label = stringResource(R.string.register_label_email),
            tag = ForgotPasswordTags.EMAIL,
            contentType = ContentType.EmailAddress,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done
            ),
            onDone = actions.submit
        ),
        state = state,
        field = RegistrationField.EMAIL
    )
    state.failure?.let { RecoveryFailure(it) }
    SubmitButton(state, R.string.forgot_request, actions.submit)
}

@Composable
private fun ResetForm(state: ForgotPasswordUiState, actions: RecoveryActions) {
    AccountEmail(state, actions)
    CodeField(state, actions)
    RecoveryField(
        value = state.password,
        onChange = actions.password,
        spec = AuthFieldSpec(
            label = stringResource(R.string.forgot_new_password),
            tag = ForgotPasswordTags.PASSWORD,
            contentType = ContentType.NewPassword,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Next
            ),
            secret = true,
            revealed = state.passwordVisible,
            trailing = { RevealToggle(state.passwordVisible, !state.isSubmitting, actions.toggle) }
        ),
        state = state,
        field = RegistrationField.PASSWORD,
        hint = stringResource(
            R.string.register_hint_password,
            RegistrationRules.PASSWORD_MIN_LENGTH,
            RegistrationRules.PASSWORD_MAX_LENGTH
        )
    )
    RecoveryField(
        value = state.confirmation,
        onChange = actions.confirmation,
        spec = AuthFieldSpec(
            label = stringResource(R.string.register_label_password_confirmation),
            tag = ForgotPasswordTags.CONFIRMATION,
            contentType = ContentType.NewPassword,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            secret = true,
            revealed = state.passwordVisible,
            onDone = actions.submit
        ),
        state = state,
        field = RegistrationField.PASSWORD_CONFIRMATION
    )
    state.failure?.let { RecoveryFailure(it) }
    SubmitButton(state, R.string.forgot_reset, actions.submit)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AuthLink(
            text = stringResource(R.string.forgot_resend),
            onClick = actions.resend,
            enabled = !state.isSubmitting,
            modifier = Modifier.testTag(ForgotPasswordTags.RESEND)
        )
    }
}

@Composable
private fun SubmitButton(state: ForgotPasswordUiState, @StringRes label: Int, onClick: () -> Unit) {
    PrimaryPill(
        onClick = onClick,
        enabled = !state.isSubmitting,
        modifier = Modifier.fillMaxWidth().testTag(ForgotPasswordTags.SUBMIT)
    ) {
        BusyLabel(
            stringResource(if (state.isSubmitting) R.string.forgot_submitting else label),
            busy = state.isSubmitting
        )
    }
}

@Composable
@Suppress("LongParameterList") // A Compose control: each parameter is one independent input.
private fun RecoveryField(
    value: String,
    onChange: (String) -> Unit,
    spec: AuthFieldSpec,
    state: ForgotPasswordUiState,
    field: RegistrationField,
    hint: String? = null
) {
    val error = state.errors[field]?.let {
        val (min, max) = lengthLimits(field)
        stringResource(errorMessage(field, it), min, max)
    }
    AuthTextField(
        value = value,
        onValueChange = onChange,
        spec = spec,
        enabled = !state.isSubmitting,
        error = error,
        hint = hint
    )
}

@Preview(showBackground = true)
@Composable
private fun ForgotPasswordScreenPreview() {
    PokeLedgerTheme { ForgotPasswordScreen(ForgotPasswordUiState(), RecoveryActions()) }
}

@Preview(showBackground = true)
@Composable
private fun ForgotPasswordResetPreview() {
    PokeLedgerTheme {
        ForgotPasswordScreen(
            ForgotPasswordUiState(email = "ash@example.com", step = RecoveryStep.RESET),
            RecoveryActions()
        )
    }
}
