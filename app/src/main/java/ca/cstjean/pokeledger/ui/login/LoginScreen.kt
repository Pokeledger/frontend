package ca.cstjean.pokeledger.ui.login

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.closeKeyboardThen
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

private val PASSWORD_KEYBOARD =
    KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done)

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
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(32.dp))
            // Panel of the mock-up ("Panneau" color).
            Surface(
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LoginForm(state, sessionLost, accountDeleted, actions)
                }
            }
        }
    }
}

@Composable
private fun LoginForm(
    state: LoginUiState,
    sessionLost: Boolean,
    accountDeleted: Boolean,
    actions: LoginActions
) {
    Text(
        text = stringResource(R.string.login_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() }
    )
    if (sessionLost) Notice(R.string.login_session_lost, LoginTags.SESSION_LOST, isError = false)
    if (accountDeleted) {
        Notice(R.string.login_account_deleted, LoginTags.ACCOUNT_DELETED, isError = false)
    }
    LoginTextField(
        value = state.identifier,
        onValueChange = actions.onIdentifierChange,
        state = state,
        options = LoginFieldOptions(
            field = LoginField.IDENTIFIER,
            label = R.string.login_label_identifier,
            tag = LoginTags.IDENTIFIER,
            contentType = ContentType.Username,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next
            )
        )
    )
    LoginTextField(
        value = state.password,
        onValueChange = actions.onPasswordChange,
        state = state,
        options = LoginFieldOptions(
            field = LoginField.PASSWORD,
            label = R.string.login_label_password,
            tag = LoginTags.PASSWORD,
            contentType = ContentType.Password,
            keyboard = PASSWORD_KEYBOARD,
            secret = true,
            onDone = actions.onSubmit,
            trailing = { PasswordToggle(state, actions) }
        )
    )
    state.failure?.let { Notice(it.message, LoginTags.FAILURE, isError = true) }
    SubmitButton(isSubmitting = state.isSubmitting, onSubmit = actions.onSubmit)
    LoginLinks(state, actions)
}

@Composable
private fun LoginLinks(state: LoginUiState, actions: LoginActions) {
    SecondaryPill(
        onClick = actions.onForgotPassword,
        enabled = !state.isSubmitting,
        modifier = Modifier.fillMaxWidth().testTag(LoginTags.FORGOT_PASSWORD)
    ) {
        Text(stringResource(R.string.login_forgot_password))
    }
    Text(
        text = stringResource(R.string.login_no_account),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    SecondaryPill(
        onClick = actions.onCreateAccount,
        enabled = !state.isSubmitting,
        modifier = Modifier.fillMaxWidth().testTag(LoginTags.CREATE_ACCOUNT)
    ) {
        Text(stringResource(R.string.login_create_account))
    }
}

// Links use the readable accent (secondary), not the button accent.
@Composable
private fun linkColors() =
    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.secondary)

@Composable
private fun PasswordToggle(state: LoginUiState, actions: LoginActions) {
    val label =
        if (state.passwordVisible) R.string.login_hide_password else R.string.login_show_password
    TextButton(
        onClick = actions.onTogglePasswordVisibility,
        enabled = !state.isSubmitting,
        colors = linkColors()
    ) {
        Text(stringResource(label))
    }
}

private data class LoginFieldOptions(
    val field: LoginField,
    @StringRes val label: Int,
    val tag: String,
    val contentType: ContentType,
    val keyboard: KeyboardOptions,
    val secret: Boolean = false,
    val onDone: () -> Unit = {},
    val trailing: (@Composable () -> Unit)? = null
)

@Composable
private fun LoginTextField(
    value: String,
    onValueChange: (String) -> Unit,
    state: LoginUiState,
    options: LoginFieldOptions
) {
    val missing = options.field in state.missing
    val errorText = if (missing) stringResource(R.string.login_error_required) else null
    val hidden = options.secret && !state.passwordVisible
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(options.label)) },
        supportingText = errorText?.let { text -> { Text(text) } },
        isError = errorText != null,
        enabled = !state.isSubmitting,
        singleLine = true,
        visualTransformation =
            if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = options.trailing,
        keyboardOptions = options.keyboard,
        keyboardActions = KeyboardActions(onDone = { options.onDone() }),
        shape = RoundedCornerShape(12.dp),
        // Focus marks use the readable accent (secondary), not the button accent.
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = MaterialTheme.colorScheme.secondary,
            focusedLabelColor = MaterialTheme.colorScheme.secondary,
            cursorColor = MaterialTheme.colorScheme.secondary,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(options.tag)
            .semantics {
                contentType = options.contentType
                if (errorText != null) error(errorText)
            }
    )
}

@Composable
private fun SubmitButton(isSubmitting: Boolean, onSubmit: () -> Unit) {
    PrimaryPill(
        onClick = onSubmit,
        enabled = !isSubmitting,
        modifier = Modifier.fillMaxWidth().testTag(LoginTags.SUBMIT)
    ) {
        if (isSubmitting) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current
                )
                Text(stringResource(R.string.login_submitting))
            }
        } else {
            Text(stringResource(R.string.login_submit))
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
