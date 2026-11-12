@file:Suppress("MatchingDeclarationName") // The finish badges, icons and shine, with their tags.

package ca.cstjean.pokeledger.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.Finish

/** Test tags of the finish badges. */
object FinishTags {
    fun badge(finish: Finish) = "finish_badge_${finish.apiValue}"
}

/** The shine drawn over a card picture (tests read it: a drawing cannot be inspected). */
val FinishShineKey = SemanticsPropertyKey<Finish>("FinishShine")
var SemanticsPropertyReceiver.finishShine by FinishShineKey

/** The icon of a finish: a plain card, a sparkle (holo), or foil stripes around the picture (reverse). */
@DrawableRes
fun finishIcon(finish: Finish): Int = when (finish) {
    Finish.NORMAL -> R.drawable.ic_finish_normal
    Finish.HOLO -> R.drawable.ic_finish_holo
    Finish.REVERSE -> R.drawable.ic_finish_reverse
}

// Foil colours: a rainbow for holo, steel for reverse. They only decorate: the icon and the text say the finish.
private val HoloFoil = listOf(
    Color(0xFFFF5F6D),
    Color(0xFFFFC371),
    Color(0xFF8BF5A1),
    Color(0xFF6FC3FF),
    Color(0xFFC08BFF)
)
private val ReverseFoil = listOf(Color(0xFF5F6B77), Color(0xFFD9E0E6), Color(0xFF7D8A97))

private object Shine {
    const val HOLO_ALPHA = 0.38f
    const val REVERSE_ALPHA = 0.22f
    const val STRIPE_ALPHA = 0.5f
}

/**
 * A finish, recognised without colour: its icon and its name (« Holo »), or its icon only when [compact]
 * (the name is then read by screen readers). Holo has a rainbow outline, reverse a steel one; the text keeps
 * the colours of the surface, so its contrast does not depend on the foil.
 */
@Composable
fun FinishBadge(
    finish: Finish,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    /** The text instead of the finish name (« Holo ×2 »). */
    text: String? = null
) {
    val label = stringResource(finishLabel(finish))
    val border = when (finish) {
        Finish.NORMAL -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        Finish.HOLO -> BorderStroke(2.dp, Brush.linearGradient(HoloFoil))
        Finish.REVERSE -> BorderStroke(2.dp, Brush.linearGradient(ReverseFoil))
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = border,
        modifier = modifier
            .testTag(FinishTags.badge(finish))
            .then(if (compact) Modifier.semantics { contentDescription = label } else Modifier)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = if (compact) 4.dp else 6.dp, vertical = 2.dp)
        ) {
            Icon(
                painter = painterResource(finishIcon(finish)),
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            if (!compact) {
                Text(
                    text = text ?: label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/** One badge per finish, in the order of [Finish]. */
@Composable
fun FinishBadges(finishes: List<Finish>, modifier: Modifier = Modifier, compact: Boolean = false) {
    // The badges go to the next line when the room is short: a badge is never squeezed letter by letter.
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        finishes.distinct().sortedBy { it.ordinal }.forEach { FinishBadge(it, compact = compact) }
    }
}

/**
 * The shine of a foil card over its picture: a rainbow sweep for holo, steel stripes for reverse, nothing
 * for a normal card. Decorative: the badge says the finish.
 */
fun Modifier.finishShine(finish: Finish?): Modifier = when (finish) {
    null, Finish.NORMAL -> this

    Finish.HOLO -> semantics { finishShine = Finish.HOLO }.drawWithContent {
        drawContent()
        drawRect(
            Brush.linearGradient(
                HoloFoil.map { it.copy(alpha = Shine.HOLO_ALPHA) },
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
        )
    }

    Finish.REVERSE -> semantics { finishShine = Finish.REVERSE }.drawWithContent {
        drawContent()
        drawRect(
            Brush.linearGradient(
                ReverseFoil.map { it.copy(alpha = Shine.REVERSE_ALPHA) },
                start = Offset(0f, size.height),
                end = Offset(size.width, 0f)
            )
        )
        // Diagonal foil stripes, alternately light and dark, across the whole card.
        val step = 6.dp.toPx()
        val stroke = 1.5.dp.toPx()
        var x = -size.height
        var light = true
        while (x < size.width) {
            drawLine(
                color = (if (light) Color.White else ReverseFoil.first())
                    .copy(alpha = Shine.STRIPE_ALPHA),
                start = Offset(x, size.height),
                end = Offset(x + size.height, 0f),
                strokeWidth = stroke
            )
            light = !light
            x += step
        }
    }
}
