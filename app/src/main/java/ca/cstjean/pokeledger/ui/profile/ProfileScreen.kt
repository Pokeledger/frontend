package ca.cstjean.pokeledger.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.ProfileField
import ca.cstjean.pokeledger.domain.profile.ProfileFieldError
import ca.cstjean.pokeledger.domain.profile.ProfileRules
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.HintText
import ca.cstjean.pokeledger.ui.common.PanelDivider
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.SectionPanel
import ca.cstjean.pokeledger.ui.common.StatusChip
import ca.cstjean.pokeledger.ui.common.readableFieldColors

@Composable
fun ProfileScreen(
    state: ProfileUiState,
    actions: ProfileActions,
    avatar: @Composable () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp)
    ) {
        ScreenTitle(stringResource(R.string.profile_title), onBack = actions.onBack)
        when {
            state.profile != null -> ProfileContent(state, actions, avatar)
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
private fun ProfileContent(
    state: ProfileUiState,
    actions: ProfileActions,
    avatar: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionPanel(title = null) { avatar() }
        AccountInformation(checkNotNull(state.profile))
        if (state.isEditing) {
            ProfileEditor(state, actions)
        } else {
            ProfileReadOnly(checkNotNull(state.profile), state, actions)
        }
        if (state.failure != null) {
            FailureMessage(state.failure, actions.onRetry, saving = state.isEditing)
        }
        if (state.saved) {
            StatusChip(
                stringResource(R.string.profile_saved),
                modifier = Modifier.testTag("profile_saved")
            )
        }
    }
}

@Composable
private fun AccountInformation(profile: OwnProfile) {
    val clipboard = LocalClipboardManager.current
    SectionPanel(stringResource(R.string.profile_account_heading)) {
        ReadOnlyField(
            stringResource(R.string.profile_username),
            profile.username,
            ProfileTags.USERNAME
        )
        HintText(stringResource(R.string.profile_id_hint))
        SecondaryPill(
            onClick = { clipboard.setText(AnnotatedString(profile.username)) },
            modifier = Modifier.fillMaxWidth().testTag(ProfileTags.COPY_ID)
        ) {
            Text(stringResource(R.string.profile_copy_id))
        }
        PanelDivider()
        ReadOnlyField(
            stringResource(R.string.social_display_name),
            profile.displayName,
            ProfileTags.PROFILE_ID
        )
    }
}

@Composable
private fun ProfileReadOnly(profile: OwnProfile, state: ProfileUiState, actions: ProfileActions) {
    SectionPanel(stringResource(R.string.profile_visibility_heading)) {
        ReadOnlyField(
            stringResource(R.string.profile_visibility),
            stringResource(profile.visibility.label()),
            ProfileTags.VISIBILITY
        )
        HintText(stringResource(profile.visibility.explanation()))
    }
    SectionPanel(stringResource(R.string.profile_contact_heading)) {
        ReadOnlyField(
            stringResource(R.string.profile_contact_message),
            profile.contactMessage ?: stringResource(R.string.profile_not_set),
            ProfileTags.CONTACT_MESSAGE
        )
        HintText(stringResource(R.string.profile_contact_explanation))
    }
    PrimaryPill(
        onClick = actions.onEdit,
        enabled = !state.isLoading,
        modifier = Modifier.fillMaxWidth().testTag(ProfileTags.EDIT)
    ) {
        Text(stringResource(R.string.profile_edit))
    }
}

@Composable
private fun ProfileEditor(state: ProfileUiState, actions: ProfileActions) {
    SectionPanel(stringResource(R.string.social_display_name)) {
        DisplayNameField(state, actions)
    }
    SectionPanel(stringResource(R.string.profile_visibility_heading)) {
        Column(modifier = Modifier.selectableGroup()) {
            ProfileVisibility.entries.forEach { visibility ->
                VisibilityChoice(
                    visibility = visibility,
                    selected = state.visibility == visibility,
                    enabled = !state.isSaving,
                    onSelect = { actions.onVisibilityChange(visibility) }
                )
            }
        }
    }
    ContactEditor(state, actions)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryPill(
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
        SecondaryPill(
            onClick = actions.onCancel,
            enabled = !state.isSaving,
            modifier = Modifier.weight(1f).testTag(ProfileTags.CANCEL)
        ) {
            Text(stringResource(R.string.profile_cancel))
        }
    }
}

@Composable
private fun ContactEditor(state: ProfileUiState, actions: ProfileActions) {
    SectionPanel(stringResource(R.string.profile_contact_heading)) {
        val error = state.fieldErrors[ProfileField.CONTACT_MESSAGE]
        val length = state.contactMessage.codePointCount(0, state.contactMessage.length)
        OutlinedTextField(
            value = state.contactMessage,
            onValueChange = actions.onContactMessageChange,
            label = { Text(stringResource(R.string.profile_contact_message)) },
            supportingText = {
                Text(
                    error.messageOrNull() ?: stringResource(
                        R.string.profile_contact_limit,
                        length,
                        ProfileRules.CONTACT_MESSAGE_MAX_LENGTH
                    )
                )
            },
            isError = error != null,
            minLines = 3,
            maxLines = 6,
            colors = readableFieldColors(),
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth().testTag(ProfileTags.CONTACT_MESSAGE)
        )
        HintText(stringResource(R.string.profile_contact_explanation))
    }
}

@Composable
private fun VisibilityChoice(
    visibility: ProfileVisibility,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onSelect
            )
            .padding(vertical = 6.dp)
            .testTag(
                if (visibility ==
                    ProfileVisibility.PUBLIC
                ) {
                    ProfileTags.PUBLIC
                } else {
                    ProfileTags.PRIVATE
                }
            )
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
            colors = RadioButtonDefaults.colors(
                selectedColor = MaterialTheme.colorScheme.secondary,
                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(stringResource(visibility.label()), fontWeight = FontWeight.Bold)
            HintText(stringResource(visibility.explanation()))
        }
    }
}

@Composable
private fun ReadOnlyField(label: String, value: String, tag: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag(tag)
        )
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
        ErrorBanner(
            stringResource(
                when (failure) {
                    ProfileFailure.NETWORK -> R.string.profile_error_network
                    ProfileFailure.SESSION_EXPIRED -> R.string.profile_error_session
                    ProfileFailure.REJECTED -> R.string.profile_error_rejected
                    ProfileFailure.CONFLICT -> R.string.profile_error_conflict
                    ProfileFailure.SERVER, null -> R.string.profile_error_server
                }
            )
        )
        // After a conflict the current profile is already shown: nothing to retry.
        if (failure != ProfileFailure.CONFLICT) {
            PrimaryPill(onClick = onRetry, modifier = Modifier.testTag(ProfileTags.RETRY)) {
                Text(
                    stringResource(
                        if (saving) R.string.profile_retry_save else R.string.profile_retry
                    )
                )
            }
        }
    }
}
