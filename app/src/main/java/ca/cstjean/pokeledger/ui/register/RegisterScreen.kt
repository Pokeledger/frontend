package ca.cstjean.pokeledger.ui.register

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
import ca.cstjean.pokeledger.domain.auth.Account
import ca.cstjean.pokeledger.domain.auth.FieldError
import ca.cstjean.pokeledger.domain.auth.RegistrationField
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/** Test tags of the sign-up screen. */
object RegisterTags {
    const val EMAIL = "register_email"
    const val USERNAME = "register_username"
    const val PASSWORD = "register_password"
    const val PASSWORD_CONFIRMATION = "register_password_confirmation"
    const val SUBMIT = "register_submit"
    const val FAILURE = "register_failure"
    const val CONTINUE = "register_continue"
    const val SIGN_IN = "register_sign_in"
}

/** Callbacks of [RegisterScreen], grouped so the screen stays independent from the ViewModel. */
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
            onSubmit = viewModel::submit,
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
                    val account = state.account
                    if (account == null) {
                        RegisterForm(state, actions)
                    } else {
                        RegisterSuccess(account, onContinue = { actions.onContinue(account) })
                    }
                }
            }
        }
    }
}

@Composable
private fun RegisterForm(state: RegisterUiState, actions: RegisterActions) {
    Text(
        text = stringResource(R.string.register_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() }
    )
    Text(
        text = stringResource(R.string.register_required_note),
        style = MaterialTheme.typography.bodyMedium
    )
    FormField(
        field = RegistrationField.EMAIL,
        value = state.email,
        onValueChange = actions.onEmailChange,
        state = state,
        options = FieldOptions(
            label = R.string.register_label_email,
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
        options = FieldOptions(
            label = R.string.register_label_username,
            hint = R.string.register_hint_username,
            tag = RegisterTags.USERNAME,
            contentType = ContentType.NewUsername,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next
            )
        )
    )
    PasswordFields(state, actions)
    state.failure?.let { FailureMessage(it) }
    SubmitButton(isSubmitting = state.isSubmitting, onSubmit = actions.onSubmit)
    TextButton(
        onClick = actions.onSignIn,
        enabled = !state.isSubmitting,
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.secondary
        ),
        modifier = Modifier.fillMaxWidth().testTag(RegisterTags.SIGN_IN)
    ) {
        Text(stringResource(R.string.register_sign_in))
    }
}

@Composable
private fun PasswordFields(state: RegisterUiState, actions: RegisterActions) {
    val toggleLabel = when (state.passwordVisible) {
        true -> R.string.register_hide_password
        false -> R.string.register_show_password
    }
    FormField(
        field = RegistrationField.PASSWORD,
        value = state.password,
        onValueChange = actions.onPasswordChange,
        state = state,
        options = FieldOptions(
            label = R.string.register_label_password,
            hint = R.string.register_hint_password,
            tag = RegisterTags.PASSWORD,
            contentType = ContentType.NewPassword,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Next
            ),
            secret = true,
            trailing = {
                TextButton(
                    onClick = actions.onTogglePasswordVisibility,
                    enabled = !state.isSubmitting,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.secondary
                    )
                ) {
                    Text(stringResource(toggleLabel))
                }
            }
        )
    )
    FormField(
        field = RegistrationField.PASSWORD_CONFIRMATION,
        value = state.passwordConfirmation,
        onValueChange = actions.onPasswordConfirmationChange,
        state = state,
        options = FieldOptions(
            label = R.string.register_label_password_confirmation,
            tag = RegisterTags.PASSWORD_CONFIRMATION,
            contentType = ContentType.NewPassword,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            secret = true,
            onDone = actions.onSubmit
        )
    )
}

/** Static description of a form field. */
private data class FieldOptions(
    @StringRes val label: Int,
    val tag: String,
    val contentType: ContentType,
    val keyboard: KeyboardOptions,
    @StringRes val hint: Int? = null,
    val secret: Boolean = false,
    val trailing: (@Composable () -> Unit)? = null,
    val onDone: () -> Unit = {}
)

@Composable
private fun FormField(
    field: RegistrationField,
    value: String,
    onValueChange: (String) -> Unit,
    state: RegisterUiState,
    options: FieldOptions
) {
    val error: FieldError? = state.fieldErrors[field]
    val (min, max) = lengthLimits(field)
    val errorText = error?.let { stringResource(errorMessage(field, it), min, max) }
    val supporting = errorText ?: options.hint?.let { stringResource(it, min, max) }
    val hidden = options.secret && !state.passwordVisible
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(options.label)) },
        supportingText = supporting?.let { text -> { Text(text) } },
        isError = error != null,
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
private fun FailureMessage(failure: RegisterFailure) {
    val message = when (failure) {
        RegisterFailure.NETWORK -> R.string.register_error_network
        RegisterFailure.SERVER -> R.string.register_error_server
        RegisterFailure.TOO_MANY_REQUESTS -> R.string.register_error_too_many_requests
    }
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(RegisterTags.FAILURE)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Text(text = stringResource(message), modifier = Modifier.padding(12.dp))
    }
}

@Composable
private fun SubmitButton(isSubmitting: Boolean, onSubmit: () -> Unit) {
    PrimaryPill(
        onClick = onSubmit,
        enabled = !isSubmitting,
        modifier = Modifier.fillMaxWidth().testTag(RegisterTags.SUBMIT)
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
                Text(stringResource(R.string.register_submitting))
            }
        } else {
            Text(stringResource(R.string.register_submit))
        }
    }
}

@Composable
private fun RegisterSuccess(account: Account, onContinue: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Text(
            text = stringResource(R.string.register_success_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = stringResource(
                R.string.register_success_message,
                account.username,
                account.email
            )
        )
        // Shown only when the automatic sign-in after the creation did not work.
        Text(text = stringResource(R.string.register_sign_in_needed))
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
