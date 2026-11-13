package ca.cstjean.pokeledger.ui.addcard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField
import ca.cstjean.pokeledger.domain.catalog.LocalCardRules
import ca.cstjean.pokeledger.ui.common.BusyButton
import ca.cstjean.pokeledger.ui.common.CardTextField
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FilterChipMenu
import ca.cstjean.pokeledger.ui.common.FilterOption
import ca.cstjean.pokeledger.ui.common.categoryLabel
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

/**
 * Alternative first step: a card the catalog does not have. The form says it is a personal card,
 * asks no official set, and never claims the card was validated by Cardex.
 */
@Composable
@Suppress("LongMethod") // One form; the released API adds the required number and verification set.
internal fun ManualStep(manual: ManualUiState, actions: AddCardActions) {
    val busy = manual.isChecking
    PersonalCardNotice()
    CardTextField(
        value = manual.draft.name,
        onValueChange = actions.onManualNameChange,
        label = stringResource(R.string.manual_label_name),
        tag = AddCardTags.MANUAL_NAME,
        error = fieldError(manual, LocalCardField.NAME),
        enabled = !busy,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
    )
    CardTextField(
        value = manual.draft.collectorNumber,
        onValueChange = actions.onManualNumberChange,
        label = stringResource(
            if (manual.usesRealLocalCards) {
                R.string.manual_label_number_required
            } else {
                R.string.manual_label_number
            }
        ),
        tag = AddCardTags.MANUAL_NUMBER,
        hint = stringResource(R.string.manual_hint_number),
        error = fieldError(manual, LocalCardField.COLLECTOR_NUMBER),
        enabled = !busy,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Next
        )
    )
    if (manual.usesRealLocalCards) {
        VerificationSetChoice(manual, actions)
    } else {
        Text(
            stringResource(R.string.manual_label_category),
            style = MaterialTheme.typography.titleMedium
        )
        CategoryChoice(
            manual.draft.category,
            enabled = !busy,
            onSelect = actions.onManualCategoryChange
        )
        CardTextField(
            value = manual.draft.rarity,
            onValueChange = actions.onManualRarityChange,
            label = stringResource(R.string.manual_label_rarity),
            tag = AddCardTags.MANUAL_RARITY,
            error = fieldError(manual, LocalCardField.RARITY),
            enabled = !busy,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onDone = actions.onSubmitManual
        )
    }
    ManualOutcome(manual, actions)
    BusyButton(
        text = stringResource(R.string.manual_submit),
        busyText = stringResource(R.string.manual_checking),
        busy = busy,
        onClick = actions.onSubmitManual,
        modifier = Modifier.testTag(AddCardTags.MANUAL_SUBMIT)
    )
}

@Composable
private fun VerificationSetChoice(manual: ManualUiState, actions: AddCardActions) {
    val busy = manual.isChecking
    Text(stringResource(R.string.manual_verification_set_hint))
    FilterChipMenu(
        label = stringResource(R.string.manual_verification_set),
        selected = manual.draft.verificationSetId.ifBlank { null },
        options = manual.sets.map { FilterOption(it.id, it.name) },
        onSelect = { if (!busy) actions.onManualSetChange(it.orEmpty()) },
        tag = "manual_verification_set"
    )
    if (manual.sets.isEmpty()) {
        BusyButton(
            text = stringResource(R.string.manual_reload_sets),
            busyText = stringResource(R.string.manual_loading_sets),
            busy = manual.isLoadingSets,
            onClick = actions.onReloadManualSets
        )
    }
}

// Says plainly that the card is the user's own, not validated by Cardex, in no official set.
@Composable
private fun PersonalCardNotice() {
    // Panel of the mock-up ("Panneau" color).
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(AddCardTags.MANUAL_NOTICE)
    ) {
        Text(
            text = stringResource(R.string.manual_notice),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun CategoryChoice(
    selected: CardCategory,
    enabled: Boolean,
    onSelect: (CardCategory) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CardCategory.entries.filter { it != CardCategory.UNKNOWN }.forEach { category ->
            FilterChip(
                selected = category == selected,
                onClick = { onSelect(category) },
                enabled = enabled,
                label = { Text(stringResource(categoryLabel(category))) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag(AddCardTags.category(category))
            )
        }
    }
}

// What the verification answered, when it did not lead to the next step.
@Composable
private fun ManualOutcome(manual: ManualUiState, actions: AddCardActions) {
    if (manual.matches.isNotEmpty()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag(AddCardTags.MANUAL_FOUND)
        ) {
            Text(
                text = stringResource(R.string.manual_found_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(stringResource(R.string.manual_found_message))
            manual.matches.forEach { card ->
                CardChoice(
                    card = card,
                    onSelect = { actions.onSelectCard(card) },
                    tag = AddCardTags.match(card.id)
                )
            }
        }
    }
    when (manual.notice) {
        ManualNotice.UNAVAILABLE -> ErrorBanner(
            text = stringResource(R.string.manual_unavailable),
            modifier = Modifier.testTag(AddCardTags.MANUAL_UNAVAILABLE)
        )

        ManualNotice.SET_REQUIRED -> ErrorBanner(stringResource(R.string.manual_set_required))

        ManualNotice.VERIFICATION_EXPIRED ->
            ErrorBanner(stringResource(R.string.manual_verification_expired))

        null -> Unit
    }
    manual.failure?.let {
        ErrorBanner(
            text = stringResource(requestFailureMessage(it)),
            modifier = Modifier.testTag(AddCardTags.MANUAL_FAILURE)
        )
    }
}

@Composable
private fun fieldError(manual: ManualUiState, field: LocalCardField): String? =
    manual.errors[field]?.let { error ->
        when {
            field == LocalCardField.NAME && error == LocalCardError.REQUIRED ->
                stringResource(R.string.manual_error_required)

            field == LocalCardField.COLLECTOR_NUMBER && error == LocalCardError.REQUIRED ->
                stringResource(R.string.manual_number_required)

            error == LocalCardError.TOO_LONG -> stringResource(
                R.string.manual_error_too_long,
                maxLength(field)
            )

            else -> stringResource(R.string.manual_error_invalid)
        }
    }

private fun maxLength(field: LocalCardField) = when (field) {
    LocalCardField.NAME -> LocalCardRules.NAME_MAX
    LocalCardField.COLLECTOR_NUMBER -> LocalCardRules.COLLECTOR_NUMBER_MAX
    LocalCardField.RARITY -> LocalCardRules.RARITY_MAX
}
