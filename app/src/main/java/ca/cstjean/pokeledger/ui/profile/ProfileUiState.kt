package ca.cstjean.pokeledger.ui.profile

import ca.cstjean.pokeledger.domain.profile.Profile
import ca.cstjean.pokeledger.domain.profile.ProfileField
import ca.cstjean.pokeledger.domain.profile.ProfileFieldError

enum class ProfileFailure { NETWORK, SESSION_EXPIRED, SERVER, REJECTED }

data class ProfileUiState(
    val profile: Profile? = null,
    val displayName: String = "",
    val bio: String = "",
    val fieldErrors: Map<ProfileField, ProfileFieldError> = emptyMap(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isEditing: Boolean = false,
    val saved: Boolean = false,
    val failure: ProfileFailure? = null
) {
    val isEmpty: Boolean
        get() = profile?.let { it.displayName == null && it.bio == null } == true
}
