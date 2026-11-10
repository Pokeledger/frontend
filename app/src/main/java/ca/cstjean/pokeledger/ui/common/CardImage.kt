package ca.cstjean.pokeledger.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import coil3.compose.SubcomposeAsyncImage

/**
 * The picture of a card, in the 5:7 proportion of a Pokémon card. Without a picture, or while it loads
 * or fails to load, a framed text says so: a missing picture never blocks the choice of a card.
 */
@Composable
fun CardImage(imageUrl: String?, cardName: String, modifier: Modifier = Modifier) {
    val frame = modifier.aspectRatio(CardFrame.RATIO)
    if (imageUrl == null) {
        ImagePlaceholder(frame)
        return
    }
    SubcomposeAsyncImage(
        model = imageUrl,
        contentDescription = stringResource(R.string.card_image_description, cardName),
        contentScale = ContentScale.Fit,
        loading = { ImagePlaceholder(Modifier.fillMaxWidth()) },
        error = { ImagePlaceholder(Modifier.fillMaxWidth()) },
        modifier = frame
    )
}

@Composable
private fun ImagePlaceholder(modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.testTag(CardImageTags.PLACEHOLDER)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
            Text(
                text = stringResource(R.string.card_image_missing),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center
            )
        }
    }
}

private object CardFrame {
    const val RATIO = 5f / 7f
}
