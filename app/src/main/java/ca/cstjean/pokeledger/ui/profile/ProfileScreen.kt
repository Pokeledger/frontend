package ca.cstjean.pokeledger.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.profile.Profile
import ca.cstjean.pokeledger.domain.profile.ProfileField
import ca.cstjean.pokeledger.domain.profile.ProfileFieldError
import ca.cstjean.pokeledger.domain.profile.ProfileRules
import ca.cstjean.pokeledger.ui.common.ScreenTitle

@Composable
fun ProfileScreen(state: ProfileUiState, actions: ProfileActions) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp)
    ) {
        TextButton(onClick = actions.onBack) {
            Text(stringResource(R.string.profile_back))
        }
        ScreenTitle(stringResource(R.string.profile_title))
        when {
            state.profile != null -> ProfileContent(state, actions)
            state.isLoading -> LoadingProfile()
            else -> FailureMessage(state.failure, actions.onRetry)
        }
    }
}

@Composable
private fun LoadingProfile() {
    CircularProgressIndicator(modifier = Modifier.padding(24.dp))
    Text(
        stringResource(R.string.profile_loading),
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun ProfileContent(state: ProfileUiState, actions: ProfileActions) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AccountInformation(checkNotNull(state.profile))
        ProfileDetails(state, actions)
        if (state.failure != null) {
            FailureMessage(state.failure, actions.onRetry, saving = state.isEditing)
        }
        if (state.saved) {
            Text(
                stringResource(R.string.profile_saved),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("profile_saved")
            )
        }
    }
}

@Composable
private fun AccountInformation(profile: Profile) {
    Text(
        stringResource(R.string.profile_private_heading),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )
    profile.email?.let {
        ReadOnlyField(stringResource(R.string.profile_email), it, ProfileTags.EMAIL)
    }
    ReadOnlyField(stringResource(R.string.profile_username), profile.username, ProfileTags.USERNAME)
}

@Composable
private fun ProfileDetails(state: ProfileUiState, actions: ProfileActions) {
    Text(
        stringResource(R.string.profile_public_heading),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp)
    )
    if (state.isEmpty && !state.isEditing) {
        Text(stringResource(R.string.profile_empty), modifier = Modifier.testTag("profile_empty"))
    }
    if (state.isEditing) {
        ProfileEditor(state, actions)
    } else {
        ProfileReadOnly(state, actions)
    }
}

@Composable
private fun ProfileEditor(state: ProfileUiState, actions: ProfileActions) {
    val nameError = state.fieldErrors[ProfileField.DISPLAY_NAME]
    OutlinedTextField(
        value = state.displayName,
        onValueChange = actions.onDisplayNameChange,
        label = { Text(stringResource(R.string.profile_display_name)) },
        supportingText = {
            Text(
                nameError.messageOrNull()
                    ?: stringResource(
                        R.string.profile_name_limit,
                        ProfileRules.DISPLAY_NAME_MAX_LENGTH
                    )
            )
        },
        isError = nameError != null,
        singleLine = true,
        enabled = !state.isSaving,
        modifier = Modifier.fillMaxWidth().testTag(ProfileTags.DISPLAY_NAME)
    )
    val bioError = state.fieldErrors[ProfileField.BIO]
    OutlinedTextField(
        value = state.bio,
        onValueChange = actions.onBioChange,
        label = { Text(stringResource(R.string.profile_bio)) },
        supportingText = {
            Text(
                bioError.messageOrNull()
                    ?: stringResource(R.string.profile_bio_limit, ProfileRules.BIO_MAX_LENGTH)
            )
        },
        isError = bioError != null,
        minLines = 3,
        maxLines = 5,
        enabled = !state.isSaving,
        modifier = Modifier.fillMaxWidth().testTag(ProfileTags.BIO)
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = actions.onSave,
            enabled = !state.isSaving,
            modifier = Modifier.weight(1f).testTag(ProfileTags.SAVE)
        ) {
            Text(
                stringResource(
                    if (state.isSaving) R.string.profile_saving else R.string.profile_save
                )
            )
        }
        OutlinedButton(
            onClick = actions.onCancel,
            enabled = !state.isSaving,
            modifier = Modifier.weight(1f).testTag(ProfileTags.CANCEL)
        ) {
            Text(stringResource(R.string.profile_cancel))
        }
    }
}

@Composable
private fun ProfileReadOnly(state: ProfileUiState, actions: ProfileActions) {
    val profile = checkNotNull(state.profile)
    ReadOnlyField(
        stringResource(R.string.profile_display_name),
        profile.displayName ?: stringResource(R.string.profile_not_set),
        ProfileTags.DISPLAY_NAME
    )
    ReadOnlyField(
        stringResource(R.string.profile_bio),
        profile.bio ?: stringResource(R.string.profile_not_set),
        ProfileTags.BIO
    )
    OutlinedButton(
        onClick = actions.onEdit,
        enabled = !state.isLoading,
        modifier = Modifier.fillMaxWidth().testTag(ProfileTags.EDIT)
    ) {
        Text(stringResource(R.string.profile_edit))
    }
}

@Composable
private fun ReadOnlyField(label: String, value: String, tag: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, modifier = Modifier.testTag(tag))
    }
}

@Composable
private fun FailureMessage(failure: ProfileFailure?, onRetry: () -> Unit, saving: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            stringResource(
                when (failure) {
                    ProfileFailure.NETWORK -> R.string.profile_error_network
                    ProfileFailure.SESSION_EXPIRED -> R.string.profile_error_session
                    ProfileFailure.REJECTED -> R.string.profile_error_rejected
                    ProfileFailure.SERVER, null -> R.string.profile_error_server
                }
            )
        )
        Button(
            onClick = onRetry,
            modifier = Modifier.testTag(ProfileTags.RETRY)
        ) {
            Text(
                stringResource(
                    if (saving) R.string.profile_retry_save else R.string.profile_retry
                )
            )
        }
    }
}

@Composable
private fun ProfileFieldError?.messageOrNull(): String? = when (this) {
    ProfileFieldError.TOO_LONG -> stringResource(R.string.profile_error_too_long)
    null -> null
}
