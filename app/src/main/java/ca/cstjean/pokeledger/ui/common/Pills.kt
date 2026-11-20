package ca.cstjean.pokeledger.ui.common

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import ca.cstjean.pokeledger.R

/** The shape and size of every action button of the app (the pills of the Évoli mock-up). */
private val PillShape = RoundedCornerShape(12.dp)
private val PillMinHeight = 44.dp
private const val DISABLED_ALPHA = 0.45f

/**
 * The main action of a screen: a pill filled with the accent colour. Same parameters as Material's `Button`, so
 * every screen uses one shape, height and padding.
 */
@Composable
fun PrimaryPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) = Pill(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    container = MaterialTheme.colorScheme.primary,
    contentColor = MaterialTheme.colorScheme.onPrimary,
    content = content
)

/** Any other action: the pill of « + Ajouter », on the variant surface. Same parameters as `OutlinedButton`. */
@Composable
fun SecondaryPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) = Pill(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    container = MaterialTheme.colorScheme.surfaceVariant,
    contentColor = MaterialTheme.colorScheme.onSurface,
    content = content
)

/** A destructive action (remove, delete, withdraw): the pill of [SecondaryPill] with the error colour. */
@Composable
fun DangerPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) = Pill(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    container = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
    content = content
)

/**
 * The label of a pill: always one line. When the pill is narrow (a tile, a dialog, a long translation), the text
 * shrinks a little instead of breaking into a second line or into pieces of a word.
 */
@Composable
fun PillLabel(text: String, modifier: Modifier = Modifier) {
    val style = LocalTextStyle.current
    Text(
        text = text,
        maxLines = 1,
        softWrap = false,
        textAlign = TextAlign.Center,
        autoSize = TextAutoSize.StepBased(
            minFontSize = PillMinFontSize,
            maxFontSize = style.fontSize.takeIf { it.isSpecified } ?: PillMaxFontSize
        ),
        modifier = modifier
    )
}

private val PillMinFontSize = 10.sp
private val PillMaxFontSize = 14.sp

@Composable
@Suppress("LongParameterList") // A Compose control: each parameter is one independent input.
private fun Pill(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    container: Color,
    contentColor: Color,
    content: @Composable RowScope.() -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = PillShape,
        color = if (enabled) container else container.copy(alpha = DISABLED_ALPHA),
        contentColor = if (enabled) contentColor else contentColor.copy(alpha = DISABLED_ALPHA),
        modifier = modifier
            .defaultMinSize(minHeight = PillMinHeight)
            .semantics { role = Role.Button }
    ) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

/**
 * « ‹ » before the title of a screen opened over another one: a small pill (the shape of the other buttons) with a
 * chevron icon, drawn as a vector so it sits exactly in the middle — the same everywhere.
 */
@Composable
fun BackPill(onClick: () -> Unit, modifier: Modifier = Modifier, tag: String = BACK_TAG) {
    val description = stringResource(R.string.action_back)
    Surface(
        onClick = onClick,
        shape = PillShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .size(width = BackPillWidth, height = BackPillHeight)
            .testTag(tag)
            .semantics {
                contentDescription = description
                role = Role.Button
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_back),
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

private val BackPillWidth = 48.dp
private val BackPillHeight = 40.dp

/** Test tag of every [BackPill]. */
const val BACK_TAG = "screen_back"

/**
 * « ‹ » of a screen whose return is already handled by a `BackHandler` (card detail, binder, extension, goal): it
 * presses the system back, so the button and the gesture always do the same thing.
 */
@Composable
fun rememberSystemBack(): (() -> Unit)? {
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    return remember(dispatcher) {
        dispatcher?.let { { it.onBackPressed() } }
    }
}
