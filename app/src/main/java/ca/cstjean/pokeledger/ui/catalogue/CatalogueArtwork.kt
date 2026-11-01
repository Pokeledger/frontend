package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R

@Composable
internal fun CatalogueArtwork(card: CatalogueCard, modifier: Modifier = Modifier) {
    val artwork = card.mockArtworkRes
    if (artwork != null) {
        Image(
            painter = painterResource(artwork),
            contentDescription = stringResource(
                R.string.catalogue_mock_artwork,
                catalogueValue(card.name, R.string.card_unnamed)
            ),
            modifier = modifier.aspectRatio(CARD_ASPECT_RATIO)
        )
    } else {
        Box(
            modifier.aspectRatio(CARD_ASPECT_RATIO)
                .background(MaterialTheme.colorScheme.secondary, RoundedCornerShape(6.dp))
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                stringResource(R.string.catalogue_image_unavailable),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

private const val CARD_ASPECT_RATIO = 100f / 140f
