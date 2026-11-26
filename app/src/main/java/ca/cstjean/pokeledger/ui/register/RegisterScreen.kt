package ca.cstjean.pokeledger.ui.register

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.Account
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.ui.common.BusyLabel
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.closeKeyboardThen
import ca.cstjean.pokeledger.ui.login.AuthFieldSpec
import ca.cstjean.pokeledger.ui.login.AuthFooter
import ca.cstjean.pokeledger.ui.login.AuthHeading
import ca.cstjean.pokeledger.ui.login.AuthNotice
import ca.cstjean.pokeledger.ui.login.AuthScaffold
import ca.cstjean.pokeledger.ui.login.AuthTextField
import ca.cstjean.pokeledger.ui.login.RevealToggle
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

object RegisterTags {
    const val EMAIL = "register_email"
    const val USERNAME = "register_username"
    const val PASSWORD = "register_password"
    const val PASSWORD_CONFIRMATION = "register_password_confirmation"
    const val SUBMIT = "register_submit"
    const val FAILURE = "register_failure"
    const val CONTINUE = "register_continue"
    const val SIGN_IN = "register_sign_in"
    const val SIGN_IN_NEEDED = "register_sign_in_needed"
}

data class RegisterActions(
    val onEmailChange: (String) -> Unit = {},
    val onUsernameChange: (String) -> Unit = {},
    val onPasswordChange: (String) -> Unit = {},
    val onPasswordConfirmationChange: (String) -> Unit = {},
    val onTogglePasswordVisibility: () -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onContinue: (Account) -> Unit = {},
    val onSignIn: () -> Unit = {}
)

/**
 * Sign-up screen bound to [RegisterViewModel]. [onRegistered] receives the email of the created
 * account when the user continues, [onSignIn] is for the user who already has one.
 */
@Composable
fun RegisterRoute(
    onRegistered: (email: String) -> Unit,
    onSignIn: () -> Unit = {},
    viewModel: RegisterViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RegisterScreen(
        state = state,
        actions = RegisterActions(
            onEmailChange = viewModel::onEmailChange,
            onUsernameChange = viewModel::onUsernameChange,
            onPasswordChange = viewModel::onPasswordChange,
            onPasswordConfirmationChange = viewModel::onPasswordConfirmationChange,
            onTogglePasswordVisibility = viewModel::onTogglePasswordVisibility,
            onSubmit = closeKeyboardThen(viewModel::submit),
            onContinue = { onRegistered(it.email) },
            onSignIn = onSignIn
        )
    )
}

@Composable
fun RegisterScreen(
    state: RegisterUiState,
    actions: RegisterActions,
    modifier: Modifier = Modifier
) {
    val account = state.account
    val heading = if (account == null) {
        AuthHeading(
            stringResource(R.string.register_title),
            stringResource(R.string.register_required_note)
        )
    } else {
        AuthHeading(stringResource(R.string.register_success_title))
    }
    val footer: (@Composable () -> Unit)? = if (account == null) {
        {
            AuthFooter(
                question = stringResource(R.string.register_have_account),
                action = stringResource(R.string.register_sign_in),
                tag = RegisterTags.SIGN_IN,
                enabled = !state.isSubmitting,
                onClick = actions.onSignIn
            )
        }
    } else {
        null
    }
    AuthScaffold(heading = heading, modifier = modifier, footer = footer) {
        if (account == null) {
            RegisterForm(state, actions)
        } else {
            RegisterSuccess(account, onContinue = { actions.onContinue(account) })
        }
    }
}

@Composable
private fun RegisterForm(state: RegisterUiState, actions: RegisterActions) {
    FormField(
        field = RegistrationField.EMAIL,
        value = state.email,
        onValueChange = actions.onEmailChange,
        state = state,
        spec = AuthFieldSpec(
            label = stringResource(R.string.register_label_email),
            tag = RegisterTags.EMAIL,
            contentType = ContentType.EmailAddress,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next
            )
        )
    )
    FormField(
        field = RegistrationField.USERNAME,
        value = state.username,
        onValueChange = actions.onUsernameChange,
        state = state,
        spec = AuthFieldSpec(
            label = stringResource(R.string.register_label_username),
            tag = RegisterTags.USERNAME,
            contentType = ContentType.NewUsername,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next
            )
        ),
        hint = R.string.register_hint_username
    )
    PasswordFields(state, actions)
    state.failure?.let { FailureMessage(it) }
    PrimaryPill(
        onClick = actions.onSubmit,
        enabled = !state.isSubmitting,
        modifier = Modifier.fillMaxWidth().testTag(RegisterTags.SUBMIT)
    ) {
        BusyLabel(
            stringResource(
                if (state.isSubmitting) R.string.register_submitting else R.string.register_submit
            ),
            busy = state.isSubmitting
        )
    }
}

@Composable
private fun PasswordFields(state: RegisterUiState, actions: RegisterActions) {
    FormField(
        field = RegistrationField.PASSWORD,
        value = state.password,
        onValueChange = actions.onPasswordChange,
        state = state,
        spec = AuthFieldSpec(
            label = stringResource(R.string.register_label_password),
            tag = RegisterTags.PASSWORD,
            contentType = ContentType.NewPassword,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Next
            ),
            secret = true,
            revealed = state.passwordVisible,
            trailing = {
                RevealToggle(
                    state.passwordVisible,
                    !state.isSubmitting,
                    actions.onTogglePasswordVisibility
                )
            }
        ),
        hint = R.string.register_hint_password
    )
    FormField(
        field = RegistrationField.PASSWORD_CONFIRMATION,
        value = state.passwordConfirmation,
        onValueChange = actions.onPasswordConfirmationChange,
        state = state,
        spec = AuthFieldSpec(
            label = stringResource(R.string.register_label_password_confirmation),
            tag = RegisterTags.PASSWORD_CONFIRMATION,
            contentType = ContentType.NewPassword,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            secret = true,
            revealed = state.passwordVisible,
            onDone = actions.onSubmit
        )
    )
}

@Composable
@Suppress("LongParameterList") // A Compose control: each parameter is one independent input.
private fun FormField(
    field: RegistrationField,
    value: String,
    onValueChange: (String) -> Unit,
    state: RegisterUiState,
    spec: AuthFieldSpec,
    @StringRes hint: Int? = null
) {
    val error: FieldError? = state.fieldErrors[field]
    val (min, max) = lengthLimits(field)
    AuthTextField(
        value = value,
        onValueChange = onValueChange,
        spec = spec,
        enabled = !state.isSubmitting,
        error = error?.let { stringResource(errorMessage(field, it), min, max) },
        hint = hint?.let { stringResource(it, min, max) }
    )
}

@Composable
private fun FailureMessage(failure: RegisterFailure) {
    val message = when (failure) {
        RegisterFailure.NETWORK -> R.string.register_error_network
        RegisterFailure.SERVER -> R.string.register_error_server
        RegisterFailure.TOO_MANY_REQUESTS -> R.string.register_error_too_many_requests
    }
    AuthNotice(stringResource(message), RegisterTags.FAILURE, isError = true)
}

@Composable
private fun RegisterSuccess(account: Account, onContinue: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Text(
            text = stringResource(
                R.string.register_success_message,
                account.username,
                account.email
            )
        )
        // Shown only when the automatic sign-in after the creation did not work.
        AuthNotice(
            stringResource(R.string.register_sign_in_needed),
            RegisterTags.SIGN_IN_NEEDED,
            isError = false
        )
        PrimaryPill(
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().testTag(RegisterTags.CONTINUE)
        ) {
            Text(stringResource(R.string.register_continue))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RegisterScreenPreview() {
    PokeLedgerTheme {
        RegisterScreen(
            state = RegisterUiState(
                email = "ash@example.com",
                username = "a",
                fieldErrors = mapOf(RegistrationField.USERNAME to FieldError.TOO_SHORT)
            ),
            actions = RegisterActions()
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun RegisterScreenDarkPreview() {
    PokeLedgerTheme(darkTheme = true) {
        RegisterScreen(state = RegisterUiState(isSubmitting = true), actions = RegisterActions())
    }
}
