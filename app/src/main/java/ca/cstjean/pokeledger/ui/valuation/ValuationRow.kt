package ca.cstjean.pokeledger.ui.valuation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.valuation.MissingPriceReason
import ca.cstjean.pokeledger.domain.valuation.ValuedPossession
import ca.cstjean.pokeledger.ui.common.FinishBadge
import ca.cstjean.pokeledger.ui.common.finishLabel
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale

/**
 * One possession on a single row that never wraps: the finish icon, the name then the set · number (cut
 * with « … » when too long), the quantity and the subtotal (or why there is none). A tap unfolds the whole
 * name and set, the unit price, its source and its reference date.
 */
@Composable
@Suppress("LongMethod") // The row, then its unfolded details.
internal fun ValuationRow(item: ValuedPossession, currency: String) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val expandedText = stringResource(R.string.valuation_row_expanded)
    val collapsedText = stringResource(R.string.valuation_row_collapsed)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { expanded = !expanded }
            .semantics(mergeDescendants = true) {
                stateDescription = if (expanded) expandedText else collapsedText
            }
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(ValuationTags.row(item.id))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FinishBadge(item.finish, compact = true)
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(item.name) }
                    metadata(item)?.let {
                        withStyle(SpanStyle(color = muted)) { append(" · $it") }
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                stringResource(R.string.valuation_row_quantity, item.quantity),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
            RowAmount(item, currency)
            Icon(
                painter = painterResource(
                    if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more
                ),
                contentDescription = null,
                tint = muted,
                modifier = Modifier.size(18.dp)
            )
        }
        if (expanded) RowDetails(item, currency)
    }
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

private fun metadata(item: ValuedPossession): String? =
    listOfNotNull(item.setName, item.number).joinToString(" · ").ifBlank { null }

// The subtotal; without a price, the reason in words, never a zero.
@Composable
private fun RowAmount(item: ValuedPossession, currency: String) {
    val subtotal = item.subtotal
    if (subtotal != null) {
        Text(
            moneyText(subtotal, currency),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false
        )
    } else {
        Text(
            stringResource(
                if (item.missingReason == MissingPriceReason.SOURCE_UNAVAILABLE) {
                    R.string.valuation_row_source_unavailable
                } else {
                    R.string.valuation_row_unknown
                }
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun RowDetails(item: ValuedPossession, currency: String) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.padding(top = 6.dp).testTag(ValuationTags.details(item.id))
    ) {
        Text(
            listOfNotNull(
                item.name,
                stringResource(finishLabel(item.finish)),
                metadata(item),
                stringResource(R.string.valuation_row_quantity, item.quantity)
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
        val price = item.price
        if (price == null) {
            Text(
                stringResource(
                    if (item.missingReason == MissingPriceReason.SOURCE_UNAVAILABLE) {
                        R.string.valuation_price_unavailable
                    } else {
                        R.string.valuation_price_unknown
                    }
                ),
                style = MaterialTheme.typography.bodySmall
            )
            return@Column
        }
        Text(
            stringResource(R.string.valuation_unit, moneyText(price.amount, currency)),
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            stringResource(
                R.string.valuation_subtotal,
                moneyText(checkNotNull(item.subtotal), currency)
            ),
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            stringResource(
                R.string.valuation_reference,
                price.source,
                dateText(price.referencedAt)
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun moneyText(amount: BigDecimal, currency: String): String {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.FRENCH
    val digits = Currency.getInstance(currency).defaultFractionDigits
    val format = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }
    return "${format.format(amount)} $currency"
}

@Composable
internal fun dateText(instant: Instant): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(LocalConfiguration.current.locales[0] ?: Locale.FRENCH)
        .withZone(ZoneId.systemDefault()).format(instant)
