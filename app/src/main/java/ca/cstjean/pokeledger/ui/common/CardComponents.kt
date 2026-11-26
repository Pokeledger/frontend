package ca.cstjean.pokeledger.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.ui.common.PrimaryPill

/** Tag of the chip of [finish], shared by every screen that offers the finish choice. */
fun finishChipTag(finish: Finish) = "finish_${finish.apiValue}"

/** Name of a card, then its collector number, set and rarity, and a badge for a personal card. */
@Composable
fun CardSummary(card: CatalogCard, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = card.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        val details =
            listOfNotNull(
                printedCollectorNumber(card),
                card.setName,
                card.rarity?.let {
                    rarityLabel(it)
                }
            )
        if (details.isNotEmpty()) {
            Text(
                text = details.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = stringResource(categoryLabel(card.category)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (card.isLocal) LocalBadge()
    }
}

@Composable
fun LocalBadge(modifier: Modifier = Modifier) {
    InfoBadge(stringResource(R.string.card_local_badge), modifier)
}

/** A small label on a card, such as « 2 doubles » or « Carte personnelle ». */
@Composable
fun InfoBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

/** One chip per finish offered by the card; the chosen one is filled with the theme accent. */
@Composable
@Suppress("LongParameterList") // A Compose control: each parameter is one independent input.
fun FinishSelector(
    available: List<Finish>,
    selected: Finish?,
    onSelect: (Finish) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** The test tag of each chip (the card detail has its own, beside the editing dialog). */
    chipTag: (Finish) -> String = ::finishChipTag
) {
    // A narrow place (a dialog) puts the last chip on the next line instead of breaking « Reverse » into pieces.
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        available.forEach { finish ->
            FilterChip(
                selected = finish == selected,
                onClick = { onSelect(finish) },
                enabled = enabled,
                label = {
                    Text(stringResource(finishLabel(finish)), maxLines = 1, softWrap = false)
                },
                // The icon of the finish: the choice does not rest on the colour alone.
                leadingIcon = {
                    Icon(
                        painter = painterResource(finishIcon(finish)),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    iconColor = MaterialTheme.colorScheme.onSurface,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag(chipTag(finish))
            )
        }
    }
}

/** Error message announced to screen readers as soon as it appears. */
@Composable
fun ErrorBanner(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Text(text = text, modifier = Modifier.padding(12.dp))
    }
}

/** Primary button that shows [busyText] with a spinner and ignores taps while [busy]. */
@Composable
@Suppress("LongParameterList") // A Compose control: each parameter is one independent input.
fun BusyButton(
    text: String,
    busyText: String,
    busy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    PrimaryPill(onClick = onClick, enabled = enabled && !busy, modifier = modifier.fillMaxWidth()) {
        BusyLabel(if (busy) busyText else text, busy)
    }
}

/** A compact request indicator that also fits dialog and outlined buttons. */
@Composable
fun BusyLabel(text: String, busy: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = LocalContentColor.current
            )
        }
        PillLabel(text)
    }
}
