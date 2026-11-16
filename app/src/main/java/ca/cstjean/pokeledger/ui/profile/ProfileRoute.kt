package ca.cstjean.pokeledger.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.domain.profile.OwnProfile

@Composable
fun ProfileRoute(
    viewModel: ProfileViewModel,
    onBack: () -> Unit,
    avatar: @Composable (
        OwnProfile,
        Boolean,
        () -> Unit
    ) -> Unit = { _, _, _ -> }
) {
    LaunchedEffect(viewModel) { viewModel.load() }
    val state = viewModel.state.collectAsStateWithLifecycle().value
    ProfileScreen(
        state = state,
        actions = ProfileActions(
            onBack = onBack,
            onEdit = viewModel::edit,
            onCancel = viewModel::cancel,
            onVisibilityChange = viewModel::changeVisibility,
            onContactMessageChange = viewModel::changeContactMessage,
            onSave = viewModel::save,
            onRetry = viewModel::retry,
            onDisplayNameChange = viewModel::changeDisplayName
        ),
        avatar = {
            state.profile?.let {
                avatar(it, !state.isEditing && !state.isSaving, viewModel::load)
            }
        }
    )
}
