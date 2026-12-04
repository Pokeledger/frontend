package ca.cstjean.pokeledger.ui.valuation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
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
import ca.cstjean.pokeledger.ui.common.printedNumber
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
internal fun ValuationRow(
    item: ValuedPossession,
    currency: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val expandedText = stringResource(R.string.valuation_row_expanded)
    val collapsedText = stringResource(R.string.valuation_row_collapsed)
    val actionText = stringResource(
        if (expanded) R.string.valuation_row_hide else R.string.valuation_row_show
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = actionText, role = Role.Button, onClick = onToggle)
            .semantics(mergeDescendants = true) {
                stateDescription = if (expanded) expandedText else collapsedText
            }
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(ValuationTags.row(item.id))
    ) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val details = metadata(item)
        LineLayout {
            FinishBadge(item.finish, compact = true)
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(item.name) }
                    details?.let {
                        withStyle(SpanStyle(color = muted)) { append(" · $it") }
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                stringResource(R.string.valuation_row_quantity, item.quantity),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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

/**
 * The single row of a line: badge, name, quantity, amount, chevron, left to right. The room goes first
 * to the badge, the chevron and the amount, then to the quantity; the name takes what is left and gives
 * way with « … ». An amount wider than the whole row ends with « … » (never cut silently); the unfolded
 * line shows it whole.
 */
@Composable
private fun LineLayout(content: @Composable () -> Unit) {
    Layout(content = content) { measurables, constraints ->
        require(measurables.size == LINE_PARTS)
        val gap = LINE_GAP.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        var left = constraints.maxWidth - gap * (LINE_PARTS - 1)
        fun measure(index: Int) = measurables[index]
            .measure(loose.copy(maxWidth = left.coerceAtLeast(0)))
            .also { left -= it.width }
        val badge = measure(BADGE)
        val chevron = measure(CHEVRON)
        val amount = measure(AMOUNT)
        val quantity = measure(QUANTITY)
        val name = measure(NAME)
        val placeables = listOf(badge, name, quantity, amount, chevron)
        val height = placeables.maxOf { it.height }
        layout(constraints.maxWidth, height) {
            var x = 0
            placeables.forEachIndexed { index, placeable ->
                // The name fills the room left, so the quantity and the amount stay aligned at the end.
                val slot = if (index == 1) {
                    placeable.width + left.coerceAtLeast(0)
                } else {
                    placeable.width
                }
                placeable.placeRelative(x, (height - placeable.height) / 2)
                x += slot + gap
            }
        }
    }
}

private const val BADGE = 0
private const val NAME = 1
private const val QUANTITY = 2
private const val AMOUNT = 3
private const val CHEVRON = 4
private const val LINE_PARTS = 5
private const val LINE_GAP = 8

// « Jungle · 51/64 »: with the printed total the app counts once it is known.
@Composable
private fun metadata(item: ValuedPossession): String? = listOfNotNull(
    item.setName,
    printedNumber(item.setName, item.number)
).joinToString(" · ").ifBlank {
    null
}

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
            overflow = TextOverflow.Ellipsis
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
            overflow = TextOverflow.Ellipsis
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
                if (price.isReadDate) {
                    R.string.valuation_reference_read
                } else {
                    R.string.valuation_reference
                },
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
