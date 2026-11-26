package ca.cstjean.pokeledger.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage

/**
 * A titled group in one rounded panel, as in « Plus ». The title uses the readable accent; the panel keeps the
 * normal text colour, so every line inside stays at full contrast.
 */
@Composable
fun SectionPanel(
    title: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        title?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(start = 8.dp, top = 8.dp).semantics { heading() }
            )
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

/** A thin line between the rows of a [SectionPanel]. */
@Composable
fun PanelDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
}

/**
 * A secondary action given by its text. It used to be text without background, which read as a stray label on the
 * phone; it is now the same pill as every other secondary action, on one line.
 */
@Composable
fun LinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    SecondaryPill(onClick = onClick, enabled = enabled, modifier = modifier) {
        PillLabel(text)
    }
}

/**
 * Outlined field colours with the readable accent for the focused border, label and cursor (Material uses the
 * fill accent, which fades into the light panels).
 */
@Composable
fun readableFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.secondary,
    focusedLabelColor = MaterialTheme.colorScheme.secondary,
    cursorColor = MaterialTheme.colorScheme.secondary,
    unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
)

/** What a [StatusChip] says at a glance; the words always say it too, never the colour alone. */
enum class ChipTone { NEUTRAL, WAITING, POSITIVE, NEGATIVE }

/** A small state label (« Ami », « En attente »): dark text on a colour that follows its [tone]. */
@Composable
fun StatusChip(text: String, modifier: Modifier = Modifier, tone: ChipTone = ChipTone.NEUTRAL) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (tone) {
        ChipTone.NEUTRAL -> scheme.secondaryContainer to scheme.onSecondaryContainer
        ChipTone.WAITING -> scheme.primaryContainer to scheme.onPrimaryContainer
        ChipTone.POSITIVE -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        ChipTone.NEGATIVE -> scheme.errorContainer to scheme.onErrorContainer
    }
    Surface(
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

/** Secondary explanation under a field or a title: muted, but still readable on panels. */
@Composable
fun HintText(text: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (center) TextAlign.Center else null,
        modifier = modifier
    )
}

/**
 * A profile photo in a circle; without a photo (or while it fails to load), the first letter of [name] on the field
 * colour, so the circle is never empty.
 */
@Composable
fun ProfileAvatar(name: String, url: String?, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val initial: @Composable () -> Unit = {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
        ) {
            Text(
                text = name.trim().take(1).uppercase(),
                fontSize = (size.value * INITIAL_RATIO).sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
    Box(modifier.size(size).clip(CircleShape)) {
        if (url == null) {
            initial()
        } else {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape),
                loading = { initial() },
                error = { initial() }
            )
        }
    }
}

private const val INITIAL_RATIO = 0.42f
