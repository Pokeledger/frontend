package ca.cstjean.pokeledger.ui.profile

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.profile.ProfileField
import ca.cstjean.pokeledger.ui.common.readableFieldColors

@Composable
internal fun DisplayNameField(state: ProfileUiState, actions: ProfileActions) {
    OutlinedTextField(
        value = state.displayName,
        onValueChange = actions.onDisplayNameChange,
        label = { Text(stringResource(R.string.social_display_name)) },
        supportingText = { Text(stringResource(R.string.social_name_rule)) },
        isError = ProfileField.DISPLAY_NAME in state.fieldErrors,
        singleLine = true,
        colors = readableFieldColors(),
        enabled = !state.isSaving,
        modifier = Modifier.fillMaxWidth()
    )
}
