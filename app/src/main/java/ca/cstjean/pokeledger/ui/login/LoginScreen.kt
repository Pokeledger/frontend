package ca.cstjean.pokeledger.ui.login

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.common.BusyLabel
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.closeKeyboardThen
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

object LoginTags {
    const val IDENTIFIER = "login_identifier"
    const val PASSWORD = "login_password"
    const val SUBMIT = "login_submit"
    const val FAILURE = "login_failure"
    const val SESSION_LOST = "login_session_lost"
    const val ACCOUNT_DELETED = "login_account_deleted"
    const val FORGOT_PASSWORD = "login_forgot_password"
    const val CREATE_ACCOUNT = "login_create_account"
}

data class LoginActions(
    val onIdentifierChange: (String) -> Unit = {},
    val onPasswordChange: (String) -> Unit = {},
    val onTogglePasswordVisibility: () -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onForgotPassword: () -> Unit = {},
    val onCreateAccount: () -> Unit = {}
)

/**
 * Sign-in screen bound to [LoginViewModel]. [sessionLost] explains why the user is back here when the
 * server ended the session, [accountDeleted] when the user deleted the account; [prefilledIdentifier] is
 * the email of an account just created. Signing in successfully does not call back: the session manager
 * switches the app to its private screens.
 */
@Composable
@Suppress("LongParameterList") // The two reasons of a sign-out, the prefill and the two ways out.
fun LoginRoute(
    sessionLost: Boolean,
    prefilledIdentifier: String,
    onForgotPassword: () -> Unit,
    onCreateAccount: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
    accountDeleted: Boolean = false
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(prefilledIdentifier) {
        if (prefilledIdentifier.isNotEmpty()) viewModel.prefill(prefilledIdentifier)
    }
    LoginScreen(
        state = state,
        sessionLost = sessionLost,
        accountDeleted = accountDeleted,
        actions = LoginActions(
            onIdentifierChange = viewModel::onIdentifierChange,
            onPasswordChange = viewModel::onPasswordChange,
            onTogglePasswordVisibility = viewModel::onTogglePasswordVisibility,
            onSubmit = closeKeyboardThen(viewModel::submit),
            onForgotPassword = onForgotPassword,
            onCreateAccount = onCreateAccount
        )
    )
}

@Composable
fun LoginScreen(
    state: LoginUiState,
    sessionLost: Boolean,
    actions: LoginActions,
    modifier: Modifier = Modifier,
    accountDeleted: Boolean = false
) {
    AuthScaffold(
        heading = AuthHeading(
            title = stringResource(R.string.login_title),
            subtitle = stringResource(R.string.login_subtitle)
        ),
        modifier = modifier,
        footer = {
            AuthFooter(
                question = stringResource(R.string.login_no_account),
                action = stringResource(R.string.login_create_account),
                tag = LoginTags.CREATE_ACCOUNT,
                enabled = !state.isSubmitting,
                onClick = actions.onCreateAccount
            )
        }
    ) {
        if (sessionLost) {
            AuthNotice(
                stringResource(R.string.login_session_lost),
                LoginTags.SESSION_LOST,
                isError = false
            )
        }
        if (accountDeleted) {
            AuthNotice(
                stringResource(R.string.login_account_deleted),
                LoginTags.ACCOUNT_DELETED,
                isError = false
            )
        }
        LoginFields(state, actions)
        state.failure?.let {
            AuthNotice(stringResource(it.message), LoginTags.FAILURE, isError = true)
        }
        PrimaryPill(
            onClick = actions.onSubmit,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth().testTag(LoginTags.SUBMIT)
        ) {
            BusyLabel(
                stringResource(
                    if (state.isSubmitting) R.string.login_submitting else R.string.login_submit
                ),
                busy = state.isSubmitting
            )
        }
    }
}

@Composable
private fun LoginFields(state: LoginUiState, actions: LoginActions) {
    val required = stringResource(R.string.login_error_required)
    AuthTextField(
        value = state.identifier,
        onValueChange = actions.onIdentifierChange,
        spec = AuthFieldSpec(
            label = stringResource(R.string.login_label_identifier),
            tag = LoginTags.IDENTIFIER,
            contentType = ContentType.Username,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next
            )
        ),
        enabled = !state.isSubmitting,
        error = required.takeIf { LoginField.IDENTIFIER in state.missing }
    )
    // The forgotten-password link sits right under the field it is about.
    Column {
        AuthTextField(
            value = state.password,
            onValueChange = actions.onPasswordChange,
            spec = AuthFieldSpec(
                label = stringResource(R.string.login_label_password),
                tag = LoginTags.PASSWORD,
                contentType = ContentType.Password,
                keyboard = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                secret = true,
                revealed = state.passwordVisible,
                onDone = actions.onSubmit,
                trailing = {
                    RevealToggle(
                        state.passwordVisible,
                        !state.isSubmitting,
                        actions.onTogglePasswordVisibility
                    )
                }
            ),
            enabled = !state.isSubmitting,
            error = required.takeIf { LoginField.PASSWORD in state.missing }
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            AuthLink(
                text = stringResource(R.string.login_forgot_password),
                onClick = actions.onForgotPassword,
                enabled = !state.isSubmitting,
                modifier = Modifier.testTag(LoginTags.FORGOT_PASSWORD)
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LoginScreenPreview() {
    PokeLedgerTheme {
        LoginScreen(
            state = LoginUiState(
                identifier = "ash@example.com",
                failure = LoginFailure.INVALID_CREDENTIALS
            ),
            sessionLost = true,
            actions = LoginActions()
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun LoginScreenDarkPreview() {
    PokeLedgerTheme(darkTheme = true) {
        LoginScreen(
            state = LoginUiState(isSubmitting = true),
            sessionLost = false,
            actions = LoginActions()
        )
    }
}
