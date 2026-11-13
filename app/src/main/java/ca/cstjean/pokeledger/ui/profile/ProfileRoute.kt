package ca.cstjean.pokeledger.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ProfileRoute(viewModel: ProfileViewModel, onBack: () -> Unit) {
    LaunchedEffect(viewModel) { viewModel.load() }
    val state = viewModel.state.collectAsStateWithLifecycle().value
    ProfileScreen(
        state = state,
        actions = ProfileActions(
            onBack = onBack,
            onEdit = viewModel::edit,
            onCancel = viewModel::cancel,
            onDisplayNameChange = viewModel::changeDisplayName,
            onBioChange = viewModel::changeBio,
            onSave = viewModel::save,
            onRetry = viewModel::retry
        )
    )
}
