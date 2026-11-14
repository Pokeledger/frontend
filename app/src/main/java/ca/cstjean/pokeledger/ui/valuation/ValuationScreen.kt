package ca.cstjean.pokeledger.ui.valuation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.valuation.CollectionValuation
import ca.cstjean.pokeledger.domain.valuation.MissingPriceReason
import ca.cstjean.pokeledger.domain.valuation.ValuedPossession
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.FinishBadge
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale

@Composable
fun ValuationRoute(viewModel: ValuationViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    ValuationScreen(state, onBack, viewModel::refresh)
}

@Composable
fun ValuationScreen(
    state: ValuationUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize()) {
        TextButton(onClick = onBack, modifier = Modifier.testTag(ValuationTags.BACK)) {
            Text(stringResource(R.string.valuation_back))
        }
        ScreenTitle(stringResource(R.string.valuation_title)) {
            TextButton(
                onClick = onRefresh,
                enabled = !state.isLoading && !state.isRefreshing,
                modifier = Modifier.testTag(ValuationTags.REFRESH)
            ) {
                Text(stringResource(R.string.valuation_refresh))
            }
        }
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            ValuationList(state, onRefresh)
        }
    }
}

@Composable
private fun ValuationList(state: ValuationUiState, onRefresh: () -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag(ValuationTags.LIST)
    ) {
        item { ValuationNotice() }
        if (state.isLoading) {
            item {
                LoadingLine(
                    stringResource(R.string.valuation_loading),
                    ValuationTags.LOADING
                )
            }
        }
        state.failure?.let { failure ->
            item {
                if (state.valuation != null) {
                    ErrorBanner(
                        stringResource(R.string.valuation_stale),
                        Modifier.testTag(ValuationTags.STALE)
                    )
                }
                FailureWithRetry(
                    failure,
                    onRefresh,
                    ValuationTags.ERROR,
                    ValuationTags.RETRY
                )
            }
        }
        state.valuation?.let { valuation ->
            if (valuation.items.isEmpty()) {
                item {
                    InfoPanel(
                        stringResource(R.string.valuation_empty_title),
                        stringResource(R.string.valuation_empty_message),
                        ValuationTags.EMPTY
                    )
                }
            } else {
                item { ValuationSummary(valuation) }
                items(valuation.items, key = {
                    it.id
                }) { ValuationRow(it, valuation.currency) }
            }
        }
    }
}

@Composable
private fun ValuationNotice() {
    ValuationPanel {
        Text(
            stringResource(R.string.valuation_approximate),
            style = MaterialTheme.typography.bodySmall
        )
        if (BuildConfig.MOCK_VALUATION) {
            HorizontalDivider()
            Text(
                stringResource(R.string.valuation_demo),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ValuationSummary(valuation: CollectionValuation) {
    ValuationPanel {
        Text(
            stringResource(
                R.string.valuation_total,
                valuation.total?.let { moneyText(it, valuation.currency) }
                    ?: stringResource(R.string.valuation_no_total)
            ),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.testTag(ValuationTags.TOTAL)
        )
        Text(stringResource(R.string.valuation_as_of, dateText(valuation.estimatedAt)))
        HorizontalDivider()
        Text(
            stringResource(
                R.string.valuation_unpriced,
                valuation.unpricedCards,
                valuation.unpricedCopies
            ),
            modifier = Modifier.testTag(ValuationTags.UNPRICED)
        )
        if (valuation.sourceUnavailable) {
            ErrorBanner(stringResource(R.string.valuation_source_unavailable))
        }
    }
}

@Composable
private fun ValuationRow(item: ValuedPossession, currency: String) {
    ValuationPanel {
        Text(
            item.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        val metadata = listOfNotNull(item.setName, item.number).joinToString(" · ")
        if (metadata.isNotBlank()) {
            Text(metadata, style = MaterialTheme.typography.bodySmall)
        }
        FinishBadge(item.finish)
        Text(stringResource(R.string.valuation_quantity, item.quantity))
        HorizontalDivider()
        val price = item.price
        if (price == null) {
            Text(
                stringResource(
                    if (item.missingReason == MissingPriceReason.SOURCE_UNAVAILABLE) {
                        R.string.valuation_price_unavailable
                    } else {
                        R.string.valuation_price_unknown
                    }
                )
            )
        } else {
            Text(stringResource(R.string.valuation_unit, moneyText(price.amount, currency)))
            Text(
                stringResource(
                    R.string.valuation_reference,
                    price.source,
                    dateText(price.referencedAt)
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                stringResource(
                    R.string.valuation_subtotal,
                    moneyText(checkNotNull(item.subtotal), currency)
                ),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ValuationPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
private fun moneyText(amount: BigDecimal, currency: String): String {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.FRENCH
    val digits = Currency.getInstance(currency).defaultFractionDigits
    val format = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }
    return "${format.format(amount)} $currency"
}

@Composable
private fun dateText(instant: Instant): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(LocalConfiguration.current.locales[0] ?: Locale.FRENCH)
        .withZone(ZoneId.systemDefault()).format(instant)
