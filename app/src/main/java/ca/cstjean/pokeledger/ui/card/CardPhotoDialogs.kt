package ca.cstjean.pokeledger.ui.card

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoRules
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.finishLabel
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/** The message of a photo that was not sent or not removed. */
@Composable
fun photoErrorMessage(error: PhotoError): String = when (error) {
    PhotoError.PermissionDenied -> stringResource(R.string.card_photo_error_permission)

    PhotoError.CameraUnavailable -> stringResource(R.string.card_photo_error_camera)

    PhotoError.Unreadable -> stringResource(R.string.card_photo_error_unreadable)

    PhotoError.TooLarge ->
        stringResource(R.string.card_photo_error_too_large, PhotoRules.MAX_BYTES / BYTES_PER_MIB)

    PhotoError.UnsupportedType -> stringResource(R.string.card_photo_error_type)

    PhotoError.NotFound -> stringResource(R.string.card_photo_error_not_found)

    is PhotoError.Request -> stringResource(requestFailureMessage(error.failure))
}

private const val BYTES_PER_MIB = 1024L * 1024L

@StringRes
private fun outcomeMessage(outcome: PhotoOutcome): Int = when (outcome) {
    PhotoOutcome.SENT -> R.string.card_photo_sent
    PhotoOutcome.REMOVED -> R.string.card_photo_removed
    PhotoOutcome.COVER -> R.string.card_photo_cover_done
}

/** While a photo is sent: a line; after: what happened, or why it failed (announced, then closable). */
@Composable
internal fun PhotoStatus(photo: CardPhotoSectionState) {
    val state = photo.state
    val error = state.error
    val outcome = state.outcome
    when {
        state.isSending -> LoadingLine(
            stringResource(R.string.card_photo_sending),
            CardDetailTags.PHOTO_SENDING
        )

        error != null -> Column(modifier = Modifier.padding(vertical = 4.dp)) {
            ErrorBanner(
                photoErrorMessage(error),
                Modifier.testTag(CardDetailTags.PHOTO_ERROR)
            )
            TextButton(onClick = photo.actions.onClearMessage) {
                Text(
                    stringResource(R.string.action_close),
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        outcome != null -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(outcomeMessage(outcome)),
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .weight(1f)
                    .testTag(CardDetailTags.PHOTO_DONE)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
            TextButton(onClick = photo.actions.onClearMessage) {
                Text(
                    stringResource(R.string.action_close),
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

/** What [PhotoStatus] needs from the detail. */
internal class CardPhotoSectionState(val state: CardPhotoUiState, val actions: CardPhotoActions)

/**
 * The photo menu of a copy: take a photo, choose one in the gallery, or go back to the catalog picture when
 * the copy has a photo. No text field: a dialog is fine here (see the decisions of AGENTS.md).
 */
@Composable
internal fun PhotoSourceDialog(possession: Possession, actions: CardPhotoActions) {
    AlertDialog(
        onDismissRequest = actions.onDismiss,
        title = {
            Text(
                stringResource(
                    R.string.card_photo_title,
                    stringResource(finishLabel(possession.finish))
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.card_photo_explanation))
                DialogChoice(
                    R.string.card_photo_camera,
                    actions.onTakePhoto,
                    CardDetailTags.PHOTO_CAMERA
                )
                DialogChoice(
                    R.string.card_photo_gallery,
                    actions.onChooseFromGallery,
                    CardDetailTags.PHOTO_GALLERY
                )
                if (possession.photoUrl != null) {
                    DialogChoice(
                        R.string.card_photo_restore,
                        actions.onRemovePhoto,
                        CardDetailTags.PHOTO_REMOVE
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = actions.onDismiss,
                modifier = Modifier.testTag(CardDetailTags.PHOTO_CANCEL)
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun DialogChoice(@StringRes text: Int, onClick: () -> Unit, tag: String) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Text(
            text = stringResource(text),
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
