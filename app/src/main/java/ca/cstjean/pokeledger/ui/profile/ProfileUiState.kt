package ca.cstjean.pokeledger.ui.profile

import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.ProfileField
import ca.cstjean.pokeledger.domain.profile.ProfileFieldError
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility

enum class ProfileFailure { NETWORK, SESSION_EXPIRED, SERVER, REJECTED, CONFLICT }

data class ProfileUiState(
    val profile: OwnProfile? = null,
    val visibility: ProfileVisibility = ProfileVisibility.PRIVATE,
    val contactMessage: String = "",
    val displayName: String = "",
    val fieldErrors: Map<ProfileField, ProfileFieldError> = emptyMap(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isEditing: Boolean = false,
    val saved: Boolean = false,
    val failure: ProfileFailure? = null
)
