package ca.cstjean.pokeledger.ui.profile

import ca.cstjean.pokeledger.domain.profile.ProfileVisibility

data class ProfileActions(
    val onBack: () -> Unit,
    val onEdit: () -> Unit,
    val onCancel: () -> Unit,
    val onVisibilityChange: (ProfileVisibility) -> Unit,
    val onContactMessageChange: (String) -> Unit,
    val onSave: () -> Unit,
    val onRetry: () -> Unit,
    val onDisplayNameChange: (String) -> Unit = {}
)
