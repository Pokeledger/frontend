package ca.cstjean.pokeledger.ui.login

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.RecoveryResult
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
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Text(
                text = stringResource(R.string.forgot_title),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (BuildConfig.MOCK_RECOVERY && !BuildConfig.MOCK_AUTH) {
                        Text(stringResource(R.string.recovery_demo_notice))
                    }
                    if (state.step == RecoveryStep.SUCCESS) {
                        Text(
                            stringResource(R.string.forgot_success),
                            modifier = Modifier.testTag(ForgotPasswordTags.SUCCESS)
                                .semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        PrimaryPill(
                            onClick = actions.recovered,
                            modifier = Modifier.fillMaxWidth().testTag(ForgotPasswordTags.CONTINUE)
                        ) { Text(stringResource(R.string.login_submit)) }
                    } else {
                        RecoveryForm(state, actions)
                    }
                    TextButton(
                        onClick = actions.back,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.secondary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag(ForgotPasswordTags.BACK)
                    ) { Text(stringResource(R.string.forgot_back)) }
                }
            }
        }
    }
}

@Composable
private fun RecoveryForm(state: ForgotPasswordUiState, actions: RecoveryActions) {
    val requesting = state.step == RecoveryStep.REQUEST
    Text(
        stringResource(if (requesting) R.string.forgot_message else R.string.forgot_neutral),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
    if (requesting) {
        RecoveryField(
            state.email,
            actions.email,
            RecoveryInput(
                R.string.register_label_email,
                ForgotPasswordTags.EMAIL,
                KeyboardType.Email
            ),
            state,
            RegistrationField.EMAIL
        )
    } else {
        ResetFields(state, actions)
    }
    state.failure?.let { RecoveryFailure(it) }
    PrimaryPill(
        onClick = actions.submit,
        enabled = !state.isSubmitting,
        modifier = Modifier.fillMaxWidth().testTag(ForgotPasswordTags.SUBMIT)
    ) {
        BusyLabel(
            stringResource(
                when {
                    state.isSubmitting -> R.string.forgot_submitting
                    requesting -> R.string.forgot_request
                    else -> R.string.forgot_reset
                }
            ),
            busy = state.isSubmitting
        )
    }
    if (!requesting) {
        TextButton(
            onClick = actions.resend,
            enabled = !state.isSubmitting,
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.secondary
            ),
            modifier = Modifier.fillMaxWidth().testTag(ForgotPasswordTags.RESEND)
        ) { Text(stringResource(R.string.forgot_resend)) }
        TextButton(
            onClick = actions.changeEmail,
            enabled = !state.isSubmitting,
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.secondary
            )
        ) {
            Text(stringResource(R.string.forgot_change_email))
        }
    }
}

@Composable
private fun ResetFields(state: ForgotPasswordUiState, actions: RecoveryActions) {
    Text(state.email)
    CodeField(state, actions)
    RecoveryField(
        state.password,
        actions.password,
        RecoveryInput(
            R.string.forgot_new_password,
            ForgotPasswordTags.PASSWORD,
            KeyboardType.Password
        ),
        state,
        RegistrationField.PASSWORD
    )
    RecoveryField(
        state.confirmation,
        actions.confirmation,
        RecoveryInput(
            R.string.register_label_password_confirmation,
            ForgotPasswordTags.CONFIRMATION,
            KeyboardType.Password
        ),
        state,
        RegistrationField.PASSWORD_CONFIRMATION
    )
    Text(
        stringResource(
            R.string.register_hint_password,
            RegistrationRules.PASSWORD_MIN_LENGTH,
            RegistrationRules.PASSWORD_MAX_LENGTH
        ),
        style = MaterialTheme.typography.bodySmall
    )
    TextButton(
        onClick = actions.toggle,
        enabled = !state.isSubmitting,
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.secondary
        )
    ) {
        Text(
            stringResource(
                if (state.passwordVisible) {
                    R.string.login_hide_password
                } else {
                    R.string.login_show_password
                }
            )
        )
    }
}

private data class RecoveryInput(val label: Int, val tag: String, val keyboard: KeyboardType)

@Composable
private fun RecoveryField(
    value: String,
    onChange: (String) -> Unit,
    input: RecoveryInput,
    state: ForgotPasswordUiState,
    field: RegistrationField
) {
    val error = state.errors[field]?.let {
        val (min, max) = lengthLimits(field)
        stringResource(errorMessage(field, it), min, max)
    }
    val secret = input.keyboard == KeyboardType.Password
    TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(input.label)) },
        enabled = !state.isSubmitting,
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        visualTransformation = if (secret && !state.passwordVisible) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = input.keyboard,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Next
        ),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = MaterialTheme.colorScheme.secondary,
            focusedLabelColor = MaterialTheme.colorScheme.secondary,
            cursorColor = MaterialTheme.colorScheme.secondary
        ),
        modifier = Modifier.fillMaxWidth().testTag(input.tag).semantics {
            contentType = if (secret) ContentType.NewPassword else ContentType.EmailAddress
        }
    )
}

@Composable
private fun CodeField(state: ForgotPasswordUiState, actions: RecoveryActions) {
    TextField(
        value = state.code,
        onValueChange = actions.code,
        label = { Text(stringResource(R.string.forgot_code)) },
        enabled = !state.isSubmitting,
        singleLine = true,
        isError = state.codeError != null,
        supportingText = state.codeError?.let {
            { Text(stringResource(R.string.forgot_code_format)) }
        },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { actions.submit() }),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = MaterialTheme.colorScheme.secondary,
            focusedLabelColor = MaterialTheme.colorScheme.secondary,
            cursorColor = MaterialTheme.colorScheme.secondary
        ),
        modifier = Modifier.fillMaxWidth().testTag(ForgotPasswordTags.CODE)
    )
}

@Composable
private fun RecoveryFailure(result: RecoveryResult) {
    val message = when (result) {
        RecoveryResult.InvalidCode -> R.string.forgot_invalid_code
        RecoveryResult.ExpiredCode -> R.string.forgot_expired_code
        RecoveryResult.Rejected -> R.string.forgot_refused
        RecoveryResult.TooManyRequests -> R.string.login_error_too_many_requests
        RecoveryResult.NetworkError -> R.string.login_error_network
        else -> R.string.login_error_server
    }
    Text(
        stringResource(message),
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag(ForgotPasswordTags.FAILURE)
            .semantics { liveRegion = LiveRegionMode.Polite }
    )
}

@Preview(showBackground = true)
@Composable
private fun ForgotPasswordScreenPreview() {
    PokeLedgerTheme { ForgotPasswordScreen(ForgotPasswordUiState(), RecoveryActions()) }
}
