package ca.cstjean.pokeledger.ui.profile

data class ProfileActions(
    val onBack: () -> Unit,
    val onEdit: () -> Unit,
    val onCancel: () -> Unit,
    val onDisplayNameChange: (String) -> Unit,
    val onBioChange: (String) -> Unit,
    val onSave: () -> Unit,
    val onRetry: () -> Unit
)
