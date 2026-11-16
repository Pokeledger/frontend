package ca.cstjean.pokeledger.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.SocialResult
import ca.cstjean.pokeledger.ui.card.PhotoPickerCallbacks
import ca.cstjean.pokeledger.ui.card.PhotoPickers
import ca.cstjean.pokeledger.ui.card.PhotoRead
import ca.cstjean.pokeledger.ui.card.rememberPhotoPickers
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.HintText
import ca.cstjean.pokeledger.ui.common.LinkButton
import ca.cstjean.pokeledger.ui.common.ProfileAvatar
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import kotlinx.coroutines.launch

@Composable
fun AvatarEditor(
    profile: OwnProfile,
    enabled: Boolean,
    onSaved: () -> Unit,
    viewModel: AvatarViewModel = hiltViewModel(key = "avatar-${profile.id}")
) {
    var busy by remember(profile.id) { mutableStateOf(false) }
    var error by rememberSaveable(profile.id) { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    fun save(photo: PhotoUpload?) {
        if (busy || !enabled) return
        scope.launch {
            busy = true
            error = null
            try {
                when (viewModel.repository.avatar(photo, profile.revision)) {
                    is SocialResult.Success -> onSaved()
                    is SocialResult.Failure -> error = R.string.social_avatar_error
                }
            } finally {
                busy = false
            }
        }
    }
    fun fail(failure: PhotoError) {
        error = when (failure) {
            PhotoError.PermissionDenied -> R.string.card_photo_error_permission
            PhotoError.CameraUnavailable -> R.string.card_photo_error_camera
            PhotoError.UnsupportedType -> R.string.card_photo_error_type
            else -> R.string.social_avatar_error
        }
    }
    val pickers = rememberPhotoPickers(
        PhotoPickerCallbacks(
            onRead = {
                when (it) {
                    is PhotoRead.Ready -> save(it.upload)
                    is PhotoRead.Refused -> fail(it.error)
                }
            },
            onCancelled = {},
            onFailed = ::fail
        ),
        roundCrop = true
    )
    AvatarControls(profile, enabled && !busy, busy, error, pickers) { save(null) }
}

/** The photo, large and centred, with « Galerie » and « Caméra » side by side and the removal below. */
@Composable
@Suppress("LongParameterList") // Independent UI state and camera/gallery/removal actions.
private fun AvatarControls(
    profile: OwnProfile,
    enabled: Boolean,
    busy: Boolean,
    error: Int?,
    pickers: PhotoPickers,
    onRemove: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ProfileAvatar(profile.displayName, profile.avatarUrl, size = 112.dp)
        Text(
            profile.displayName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            "@${profile.username}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SecondaryPill(
                onClick = pickers.chooseFromGallery,
                enabled = enabled,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.social_avatar_gallery)) }
            SecondaryPill(
                onClick = pickers.takePhoto,
                enabled = enabled,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.social_avatar_camera)) }
        }
        if (profile.avatarUrl != null) {
            LinkButton(
                stringResource(R.string.social_remove_avatar),
                onClick = onRemove,
                enabled = enabled
            )
        }
        if (busy) HintText(stringResource(R.string.profile_saving))
        error?.let { ErrorBanner(stringResource(it)) }
    }
}
