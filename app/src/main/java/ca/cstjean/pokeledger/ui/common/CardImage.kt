package ca.cstjean.pokeledger.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.Finish
import coil3.compose.SubcomposeAsyncImage

/**
 * The picture of a card, in the 5:7 proportion of a Pokémon card: the user's own photo of the copy
 * ([photoUrl]) when there is one, otherwise the catalog picture ([imageUrl]). Without a picture, or while it
 * fails to load, a neutral frame says so. A pending image has a small spinner: a missing picture never
 * blocks the choice of a card. A holo or reverse [finish] adds its shine over the picture or the frame.
 */
@Composable
@Suppress("LongParameterList") // A Compose control: each parameter is one independent input.
fun CardImage(
    imageUrl: String?,
    cardName: String,
    modifier: Modifier = Modifier,
    finish: Finish? = null,
    photoUrl: String? = null,
    /** A dashed outline instead of the filled frame: a card not owned yet (the goals). */
    dashed: Boolean = false
) {
    // The frame carries the caller's modifier and the shine; the picture or the stand-in sits inside it.
    Box(
        modifier = modifier
            .aspectRatio(CardFrame.RATIO)
            .clip(RoundedCornerShape(8.dp))
            .finishShine(finish)
    ) {
        val url = photoUrl ?: imageUrl
        if (url == null) {
            ImagePlaceholder(Modifier.fillMaxSize(), dashed)
        } else {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = if (photoUrl != null) {
                    stringResource(R.string.card_photo_description, cardName)
                } else {
                    stringResource(R.string.card_image_description, cardName)
                },
                contentScale = ContentScale.Fit,
                loading = { ImagePlaceholder(Modifier.fillMaxSize(), dashed, loading = true) },
                error = { ImagePlaceholder(Modifier.fillMaxSize(), dashed) },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(if (photoUrl != null) CardImageTags.PHOTO else CardImageTags.IMAGE)
            )
        }
    }
}

// A neutral frame; its text only when it fits (a thumbnail of a list keeps it for screen readers).
@Composable
private fun ImagePlaceholder(modifier: Modifier, dashed: Boolean, loading: Boolean = false) {
    val missing = stringResource(R.string.card_image_missing)
    val waiting = stringResource(R.string.card_image_loading)
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (dashed) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .then(
                if (dashed) {
                    Modifier.border(
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        RoundedCornerShape(8.dp)
                    )
                } else {
                    Modifier
                }
            )
            .testTag(CardImageTags.PLACEHOLDER)
    ) {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp).semantics { contentDescription = waiting },
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.secondary
                )
            } else if (maxWidth >= CardFrame.MIN_TEXT_WIDTH) {
                Text(
                    text = missing,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(4.dp).wrapContentSize()
                )
            } else {
                Box(
                    Modifier.fillMaxSize().semantics { contentDescription = missing }
                )
            }
        }
    }
}

private object CardFrame {
    const val RATIO = 5f / 7f
    val MIN_TEXT_WIDTH = 64.dp
}
