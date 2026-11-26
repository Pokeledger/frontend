package ca.cstjean.pokeledger.ui.login

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.RecoveryResult

// Pieces of the recovery card (ForgotPasswordScreen.kt): the account email, the code field and the failure message.

/** The account the code was sent for, with the way back to the first step to use another email. */
@Composable
internal fun AccountEmail(state: ForgotPasswordUiState, actions: RecoveryActions) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
        ) {
            Text(
                text = state.email,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            AuthLink(
                text = stringResource(R.string.forgot_change_email),
                onClick = actions.changeEmail,
                enabled = !state.isSubmitting
            )
        }
    }
}

@Composable
internal fun CodeField(state: ForgotPasswordUiState, actions: RecoveryActions) {
    AuthTextField(
        value = state.code,
        onValueChange = actions.code,
        spec = AuthFieldSpec(
            label = stringResource(R.string.forgot_code),
            tag = ForgotPasswordTags.CODE,
            contentType = ContentType.SmsOtpCode,
            keyboard = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Next
            ),
            secret = true
        ),
        enabled = !state.isSubmitting,
        error = state.codeError?.let { stringResource(R.string.forgot_code_format) }
    )
}

@Composable
internal fun RecoveryFailure(result: RecoveryResult) {
    val message = when (result) {
        RecoveryResult.InvalidCode -> R.string.forgot_invalid_code
        RecoveryResult.ExpiredCode -> R.string.forgot_expired_code
        RecoveryResult.Rejected -> R.string.forgot_refused
        RecoveryResult.TooManyRequests -> R.string.login_error_too_many_requests
        RecoveryResult.NetworkError -> R.string.login_error_network
        else -> R.string.login_error_server
    }
    AuthNotice(stringResource(message), ForgotPasswordTags.FAILURE, isError = true)
}
