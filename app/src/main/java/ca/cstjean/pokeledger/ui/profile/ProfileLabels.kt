package ca.cstjean.pokeledger.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.profile.ProfileFieldError
import ca.cstjean.pokeledger.domain.profile.ProfileRules
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility

internal fun ProfileVisibility.label() = when (this) {
    ProfileVisibility.PUBLIC -> R.string.profile_visibility_public
    ProfileVisibility.PRIVATE -> R.string.profile_visibility_private
}

internal fun ProfileVisibility.explanation() = when (this) {
    ProfileVisibility.PUBLIC -> R.string.profile_visibility_public_explanation
    ProfileVisibility.PRIVATE -> R.string.profile_visibility_private_explanation
}

@Composable
internal fun ProfileFieldError?.messageOrNull(): String? = when (this) {
    ProfileFieldError.TOO_LONG -> stringResource(
        R.string.profile_error_too_long,
        ProfileRules.CONTACT_MESSAGE_MAX_LENGTH
    )

    null -> null
}
