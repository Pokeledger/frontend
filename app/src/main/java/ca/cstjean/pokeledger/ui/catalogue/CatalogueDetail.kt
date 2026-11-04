package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R

@Composable
internal fun CatalogueDetail(state: CatalogueDetailState, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(
            rememberScrollState()
        ).padding(16.dp).testTag("detail"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            state.loading -> CatalogueLoading()
            state.error != null -> CatalogueFailure(state.error, onRetry)
            state.card != null -> CatalogueCardInformation(state.card)
        }
    }
}

@Composable
private fun CatalogueCardInformation(card: CatalogueCard) {
    Text(
        catalogueValue(card.name, R.string.card_unnamed),
        style = MaterialTheme.typography.headlineSmall
    )
    CatalogueArtwork(card, Modifier.width(160.dp))
    CatalogueInformation(R.string.filter_extension, card.extensionName)
    CatalogueInformation(R.string.filter_category, stringResource(card.category.labelRes))
    CatalogueInformation(R.string.card_number, card.collectionNumber)
    CatalogueInformation(R.string.filter_rarity, card.rarity?.let { stringResource(it.labelRes) })
    CatalogueInformation(
        R.string.filter_finish,
        card.finishes.takeIf {
            it.isNotEmpty()
        }?.map { stringResource(it.labelRes) }?.joinToString()
    )
}

@Composable
private fun CatalogueInformation(labelRes: Int, value: String?) {
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium)
        Text(catalogueValue(value))
    }
}
