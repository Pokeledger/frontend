package ca.cstjean.pokeledger.ui.addcard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.ui.card.photoErrorMessage
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.CardSummary
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FinishSelector
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.quantityErrorMessage
import ca.cstjean.pokeledger.ui.common.requestFailureMessage
import coil3.compose.AsyncImage

/** Second step: the chosen card, its finish and the number of copies to add. */
@Suppress("LongMethod") // Card, finish, quantity, photo of the scan, then the confirmation.
@Composable
internal fun DetailsStep(state: AddCardUiState, actions: AddCardActions) {
    val card = state.selected ?: return
    val busy = state.isSubmitting
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        // The catalogue picture beside the card: the user sees which card is added (P2A26E1-152).
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            CardImage(
                imageUrl = card.imageUrl,
                cardName = card.name,
                finish = state.finish,
                modifier = Modifier.width(DETAILS_IMAGE_WIDTH).testTag(AddCardTags.IMAGE)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CardSummary(card)
                if (card.isLocal) {
                    Text(
                        text = stringResource(R.string.manual_notice),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                // An outlined button lines up with the text above it (a text button has an inner margin).
                SecondaryPill(
                    onClick = actions.onBack,
                    enabled = !busy,
                    modifier = Modifier.testTag(AddCardTags.CHANGE_CARD)
                ) {
                    Text(
                        text = stringResource(R.string.add_change_card),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
    Text(stringResource(R.string.add_finish_label), style = MaterialTheme.typography.titleMedium)
    FinishSelector(
        available = card.availableFinishes,
        selected = state.finish,
        onSelect = actions.onSelectFinish,
        enabled = !busy
    )
    Text(stringResource(R.string.add_quantity_label), style = MaterialTheme.typography.titleMedium)
    QuantityStepper(state, actions)
    state.scanPhoto?.let { ScanPhotoChoice(it, state, actions) }
    state.failure?.let {
        ErrorBanner(
            text = stringResource(addFailureMessage(it)),
            modifier = Modifier.testTag(AddCardTags.FAILURE)
        )
    }
    val photoError = state.photoError
    if (state.photoPendingFor != null && photoError != null && !busy) {
        PhotoFailure(photoError, actions)
        return
    }
    BusyButton(
        text = stringResource(R.string.add_confirm),
        busyText = stringResource(
            if (state.isSavingPhoto) R.string.addcard_photo_sending else R.string.add_confirming
        ),
        busy = busy,
        onClick = actions.onConfirm,
        modifier = Modifier.testTag(AddCardTags.CONFIRM)
    )
}

// − and + around a text field: tapping is quick, and typing allows any quantity.
@Composable
private fun QuantityStepper(state: AddCardUiState, actions: AddCardActions) {
    val busy = state.isSubmitting
    val decrease = stringResource(R.string.add_quantity_decrease)
    val increase = stringResource(R.string.add_quantity_increase)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        SecondaryPill(
            onClick = actions.onDecrease,
            enabled = !busy,
            modifier = Modifier
                .width(56.dp)
                .padding(top = 4.dp)
                .testTag(AddCardTags.MINUS)
                .semantics { contentDescription = decrease }
        ) {
            Text("−")
        }
        CardTextField(
            value = state.quantityText,
            onValueChange = actions.onQuantityChange,
            label = stringResource(R.string.add_quantity_label),
            tag = AddCardTags.QUANTITY,
            error = state.quantityError?.let { stringResource(quantityErrorMessage(it)) },
            enabled = !busy,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            onDone = actions.onConfirm,
            modifier = Modifier.weight(1f)
        )
        SecondaryPill(
            onClick = actions.onIncrease,
            enabled = !busy,
            modifier = Modifier
                .width(56.dp)
                .padding(top = 4.dp)
                .testTag(AddCardTags.PLUS)
                .semantics { contentDescription = increase }
        ) {
            Text("+")
        }
    }
}

/**
 * « Utiliser la photo du scan pour cette carte » (P2A26E1-147): the photo is shown, and sent only if the box
 * is checked. It then shows in the collection instead of the original picture; the catalog does not change.
 */
@Composable
private fun ScanPhotoChoice(photo: PhotoUpload, state: AddCardUiState, actions: AddCardActions) {
    val description = stringResource(R.string.addcard_scan_photo_description)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = state.useScanPhoto,
                enabled = !state.isSubmitting,
                role = Role.Checkbox,
                onValueChange = actions.onUseScanPhotoChange
            )
            .testTag(AddCardTags.SCAN_PHOTO)
    ) {
        AsyncImage(
            model = photo.bytes,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(56.dp)
                .aspectRatio(SCAN_PHOTO_RATIO)
                .clip(RoundedCornerShape(8.dp))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.addcard_scan_photo),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = stringResource(R.string.addcard_scan_photo_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Checkbox(
            checked = state.useScanPhoto,
            onCheckedChange = null,
            enabled = !state.isSubmitting
        )
    }
}

/** The card is added, its photo is not: say why, then send it again or leave without it. */
@Composable
private fun PhotoFailure(error: PhotoError, actions: AddCardActions) {
    ErrorBanner(
        text = stringResource(R.string.addcard_photo_failed, photoErrorMessage(error)),
        modifier = Modifier.testTag(AddCardTags.PHOTO_FAILURE)
    )
    PrimaryPill(
        onClick = actions.onRetryPhoto,
        modifier = Modifier.fillMaxWidth().testTag(AddCardTags.PHOTO_RETRY)
    ) {
        Text(stringResource(R.string.addcard_photo_retry))
    }
    SecondaryPill(
        onClick = actions.onSkipPhoto,
        modifier = Modifier.fillMaxWidth().testTag(AddCardTags.PHOTO_SKIP)
    ) {
        Text(stringResource(R.string.addcard_photo_skip))
    }
}

/** The proportion of a Pokémon card. */
private const val SCAN_PHOTO_RATIO = 5f / 7f
private val DETAILS_IMAGE_WIDTH = 96.dp

private fun addFailureMessage(failure: AddFailure): Int = when (failure) {
    AddFailure.CardNotFound -> R.string.add_error_card_not_found
    AddFailure.FinishNotAvailable -> R.string.add_error_finish_not_available
    AddFailure.Overflow -> R.string.add_error_overflow
    is AddFailure.Request -> requestFailureMessage(failure.failure)
}
