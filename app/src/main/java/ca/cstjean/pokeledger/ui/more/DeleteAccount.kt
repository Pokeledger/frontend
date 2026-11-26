package ca.cstjean.pokeledger.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.DeleteAccountResult
import ca.cstjean.pokeledger.domain.auth.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why the account was not deleted; null while nothing went wrong. */
enum class DeleteAccountProblem {
    EMPTY_PASSWORD,
    WRONG_PASSWORD,
    TOO_MANY_REQUESTS,
    NETWORK,
    SERVER
}

data class DeleteAccountUiState(
    val password: String = "",
    val isDeleting: Boolean = false,
    val problem: DeleteAccountProblem? = null
)

/**
 * « Supprimer mon compte » (`DELETE /auth/account`, P2A26E1-199, RM-ACC-11): the current password confirms it.
 * Once deleted, the session manager signs out and the sign-in screen says why; a wrong password keeps the
 * session and shows the error on the field. The password lives only in this state, never in saved state.
 */
@HiltViewModel
class DeleteAccountViewModel @Inject constructor(private val session: SessionManager) :
    ViewModel() {
    private val mutableState = MutableStateFlow(DeleteAccountUiState())
    val state: StateFlow<DeleteAccountUiState> = mutableState.asStateFlow()

    fun onPasswordChange(value: String) =
        mutableState.update { it.copy(password = value, problem = null) }

    fun delete() {
        val current = mutableState.value
        if (current.isDeleting) return
        // Auth checks the body before the session: an empty password is refused here, never sent.
        if (current.password.isEmpty()) {
            mutableState.update { it.copy(problem = DeleteAccountProblem.EMPTY_PASSWORD) }
            return
        }
        mutableState.update { it.copy(isDeleting = true, problem = null) }
        viewModelScope.launch {
            val problem = when (session.deleteAccount(current.password)) {
                // The app leaves the private screens: nothing to show here.
                DeleteAccountResult.Deleted, DeleteAccountResult.SessionLost -> null

                DeleteAccountResult.WrongPassword -> DeleteAccountProblem.WRONG_PASSWORD

                DeleteAccountResult.TooManyRequests -> DeleteAccountProblem.TOO_MANY_REQUESTS

                DeleteAccountResult.NetworkError -> DeleteAccountProblem.NETWORK

                DeleteAccountResult.ServerError -> DeleteAccountProblem.SERVER
            }
            mutableState.update { it.copy(isDeleting = false, problem = problem) }
        }
    }

    /** Leaves the dialog: the password typed is forgotten. */
    fun reset() = mutableState.update { DeleteAccountUiState() }
}

@Composable
fun DeleteAccountRoute(viewModel: DeleteAccountViewModel, onDismiss: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DeleteAccountDialog(
        state = state,
        onPasswordChange = viewModel::onPasswordChange,
        onConfirm = viewModel::delete,
        onDismiss = {
            if (!state.isDeleting) {
                viewModel.reset()
                onDismiss()
            }
        }
    )
}

@Composable
fun DeleteAccountDialog(
    state: DeleteAccountUiState,
    onPasswordChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_account_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.delete_account_text))
                OutlinedTextField(
                    value = state.password,
                    onValueChange = onPasswordChange,
                    label = { Text(stringResource(R.string.delete_account_password)) },
                    singleLine = true,
                    enabled = !state.isDeleting,
                    isError = state.problem == DeleteAccountProblem.EMPTY_PASSWORD ||
                        state.problem == DeleteAccountProblem.WRONG_PASSWORD,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag(MoreTags.DELETE_ACCOUNT_PASSWORD)
                )
                state.problem?.let { problem ->
                    Text(
                        stringResource(problem.message()),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag(MoreTags.DELETE_ACCOUNT_PROBLEM)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !state.isDeleting,
                modifier = Modifier.testTag(MoreTags.DELETE_ACCOUNT_CONFIRM)
            ) {
                Text(
                    stringResource(
                        if (state.isDeleting) {
                            R.string.delete_account_deleting
                        } else {
                            R.string.delete_account_confirm
                        }
                    ),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.isDeleting) {
                Text(stringResource(R.string.delete_account_keep))
            }
        }
    )
}

private fun DeleteAccountProblem.message() = when (this) {
    DeleteAccountProblem.EMPTY_PASSWORD -> R.string.delete_account_empty_password
    DeleteAccountProblem.WRONG_PASSWORD -> R.string.delete_account_wrong_password
    DeleteAccountProblem.TOO_MANY_REQUESTS -> R.string.delete_account_too_many
    DeleteAccountProblem.NETWORK -> R.string.delete_account_network
    DeleteAccountProblem.SERVER -> R.string.delete_account_server
}
