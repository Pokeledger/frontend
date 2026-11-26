@file:Suppress("TooManyFunctions") // The small building blocks of the Évoli mock-up.

package ca.cstjean.pokeledger.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.Priority
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.goals.priorityLabel

/**
 * Title of a screen (« Collection », « Catalogue »…), with an optional action on the right and, for a screen opened
 * over another one, « ‹ » on the left ([onBack]): the same place and size everywhere, on the line of the title.
 */
@Composable
fun ScreenTitle(
    text: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backTag: String = BACK_TAG,
    action: (@Composable () -> Unit)? = null
) {
    // Always the height of a touch target (48 dp, like the icon actions of the Collection): a title with or
    // without actions (the Collection's tabs) never moves.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .heightIn(min = TITLE_MIN_HEIGHT),
        verticalAlignment = Alignment.CenterVertically
    ) {
        onBack?.let { BackPill(it, Modifier.padding(end = 12.dp), backTag) }
        // One line: beside an action (« Actualiser »), a long title shrinks instead of breaking in two.
        Text(
            text = text,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(
                minFontSize = TITLE_MIN_FONT_SP.sp,
                maxFontSize = MaterialTheme.typography.headlineSmall.fontSize
            ),
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        action?.let {
            Spacer(Modifier.width(8.dp))
            it()
        }
    }
}

/** The small rounded button of the mock-up (« + Créer »). */
@Composable
fun PillButton(text: String, onClick: () -> Unit, tag: String, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.testTag(tag)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

/**
 * The rounded search field of the mock-up, its placeholder on one line from the left.
 * [compact] makes it lower (about 40 dp instead of 56 dp).
 */
@Composable
@Suppress("LongParameterList") // A Compose field: each parameter is one independent input.
fun SearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    tag: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailing: (@Composable () -> Unit)? = null,
    compact: Boolean = false
) {
    if (compact) {
        CompactSearchPill(
            value,
            onValueChange,
            placeholder,
            tag,
            modifier,
            error,
            keyboardOptions,
            trailing
        )
        return
    }
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { SearchPlaceholder(placeholder) },
        supportingText = error?.let { text -> { Text(text) } },
        isError = error != null,
        singleLine = true,
        trailingIcon = trailing,
        keyboardOptions = keyboardOptions,
        keyboardActions = KeyboardActions.Default,
        shape = RoundedCornerShape(14.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            cursorColor = MaterialTheme.colorScheme.secondary,
            focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag)
            .semantics {
                contentDescription = placeholder
                if (error != null) error(error)
            }
    )
}

// The hint of a search field: from the left, on one line, cut with « … » when the field is narrow (the
// chip of the field takes part of the width).
@Composable
private fun SearchPlaceholder(text: String) {
    Text(
        text = text,
        textAlign = TextAlign.Start,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth()
    )
}

/** One choice of a [FilterChipMenu]: [value] null means « every value ». */
data class FilterOption<T>(
    val value: T?,
    val label: String,
    val enabled: Boolean = true,
    /** What the chip shows once this option is chosen, when [label] is too long for a chip. */
    val shortLabel: String? = null
)

/**
 * A filter of the mock-up (« Extension », « Rareté »…): a chip that opens its choices. The chip shows the
 * chosen value, filled with the accent, or its [label] when nothing is chosen.
 */
@Composable
@Suppress("LongParameterList", "CyclomaticComplexMethod", "LongMethod") // A Compose control.
fun <T> FilterChipMenu(
    label: String,
    selected: T?,
    options: List<FilterOption<T>>,
    onSelect: (T?) -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    /** The chip fills the width it is given, its text centred (a row of chips of the same size). */
    fill: Boolean = false,
    /** A fixed height, the text centred in it (to sit level with other controls of that height). */
    chipHeight: Dp? = null,
    onOpen: () -> Unit = {}
) {
    var open by remember { mutableStateOf(false) }
    val chosen = options.firstOrNull { it.value != null && it.value == selected }
    Box(modifier = modifier) {
        Surface(
            onClick = {
                onOpen()
                open = true
            },
            shape = RoundedCornerShape(10.dp),
            color = if (chosen != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = if (chosen != null) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier
                .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                .then(if (chipHeight != null) Modifier.height(chipHeight) else Modifier)
                .testTag(tag)
                .semantics { contentDescription = chosen?.let { "$label : ${it.label}" } ?: label }
        ) {
            Text(
                text = chosen?.let { it.shortLabel ?: it.label } ?: label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                    .then(
                        if (chipHeight != null) {
                            Modifier.fillMaxHeight().wrapContentHeight(Alignment.CenterVertically)
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = if (fill) 6.dp else 18.dp, vertical = 8.dp)
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val item: @Composable (FilterOption<T>) -> Unit = { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    enabled = option.enabled,
                    onClick = {
                        open = false
                        onSelect(option.value)
                    },
                    modifier = Modifier.testTag("${tag}_${option.value ?: "all"}")
                )
            }
            if (options.size > LAZY_MENU_THRESHOLD) {
                // A long list (the Pokémon: up to 1025) composes only the choices in view.
                LazyColumn(modifier = Modifier.size(LAZY_MENU_WIDTH, LAZY_MENU_HEIGHT)) {
                    items(options.size) { item(options[it]) }
                }
            } else {
                options.forEach { item(it) }
            }
        }
    }
}

/**
 * A card of the inventory grid: its picture (the user's [photoUrl] first) with the shine of [shine], its
 * name, [subtitle], the [finishes] owned as icons, and an optional [badge].
 */
@Composable
@Suppress("LongParameterList") // A Compose control: each parameter is one independent input.
fun CardTile(
    card: CatalogCard,
    subtitle: String,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    finishes: List<Finish> = emptyList(),
    shine: Finish? = null,
    photoUrl: String? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        CardImage(
            imageUrl = card.imageUrl,
            cardName = card.name,
            finish = shine,
            photoUrl = photoUrl,
            modifier = Modifier.fillMaxWidth()
        )
        if (finishes.isNotEmpty()) FinishBadges(finishes, compact = true)
        Text(
            text = card.name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        badge?.let { InfoBadge(it, Modifier.testTag("${tag}_badge")) }
        if (card.isLocal) LocalBadge()
    }
}

/**
 * A line of the catalogue: the picture (or its neutral frame), the name, the extension and the number, then
 * the finishes the card exists in, each with its icon and name.
 */
@Composable
fun CardLine(
    card: CatalogCard,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    /** A badge under the finishes (« Dans l'objectif »), or null. */
    badge: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        CardImage(card.imageUrl, card.name, Modifier.width(44.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = card.name, style = MaterialTheme.typography.titleMedium)
            Text(
                text = cardReference(card),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FinishBadges(card.availableFinishes, Modifier.padding(top = 2.dp))
            // Under the texts, not beside them: the finishes keep the width of the line.
            badge?.let { InfoBadge(it, Modifier.padding(top = 2.dp)) }
        }
        if (card.isLocal) LocalBadge()
    }
}

/** « 151 · 133/165 »: the extension and the number, what identifies a card printed. */
@Composable
fun cardReference(card: CatalogCard): String {
    val set = card.setName ?: stringResource(R.string.card_no_set)
    return listOfNotNull(set, printedCollectorNumber(card)).joinToString(" · ")
}

/** Progress bar of a goal, accent on the field colour. */
@Composable
fun GoalProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {},
        modifier = modifier.fillMaxWidth().height(8.dp)
    )
}

/** Priority of a wanted card: Haute filled, Moyenne on the field colour, Basse outlined. */
@Composable
fun PriorityPill(priority: Priority, modifier: Modifier = Modifier) {
    val (container, border) = when (priority) {
        Priority.HIGH -> MaterialTheme.colorScheme.primary to null
        Priority.MEDIUM -> MaterialTheme.colorScheme.surfaceVariant to null
        Priority.LOW -> Color.Transparent to BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    }
    Surface(
        shape = CircleShape,
        color = container,
        contentColor = if (priority == Priority.HIGH) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        border = border,
        modifier = modifier
    ) {
        Text(
            text = stringResource(priorityLabel(priority)),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
        )
    }
}

/** A row of the card detail: the label on the left, the value on the right. */
@Composable
fun DetailRow(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The label keeps its width; the value takes the rest (« 6 (Normale ×3, Holo ×3) » used to break
            // inside half the row).
            Text(text = label, modifier = Modifier.padding(end = 16.dp))
            Text(
                text = value,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    }
}

@Composable
fun LoadingLine(text: String, tag: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .padding(16.dp)
            .testTag(tag)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(24.dp)
        )
        Text(text)
    }
}

/** A request that failed, with « Réessayer ». */
@Composable
fun FailureWithRetry(
    failure: RequestFailure,
    onRetry: () -> Unit,
    tag: String,
    retryTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.padding(16.dp).testTag(tag)
    ) {
        ErrorBanner(stringResource(requestFailureMessage(failure)))
        SecondaryPill(onClick = onRetry, modifier = Modifier.testTag(retryTag)) {
            Text(stringResource(R.string.action_retry))
        }
    }
}

/** An explanation in a panel: an empty list, a feature to come. */
@Composable
fun InfoPanel(title: String, message: String, tag: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().padding(16.dp).testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(text = message, textAlign = TextAlign.Center)
        }
    }
}

/** Beyond this many choices, a filter menu is a lazy list of a fixed size. */
private const val LAZY_MENU_THRESHOLD = 30
private const val TITLE_MIN_FONT_SP = 16
private val TITLE_MIN_HEIGHT = 48.dp
private val LAZY_MENU_WIDTH = 240.dp
private val LAZY_MENU_HEIGHT = 360.dp

/** Space between the filter chips of a row. */
val FilterSpacing = Arrangement.spacedBy(12.dp)

// The same field with less room above and below the text: the M3 field keeps 56 dp, this one only what it holds.
@Composable
@Suppress("LongParameterList") // Same inputs as SearchPill.
private fun CompactSearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    tag: String,
    modifier: Modifier,
    error: String?,
    keyboardOptions: KeyboardOptions,
    trailing: (@Composable () -> Unit)?
) {
    val interactionSource = remember { MutableInteractionSource() }
    val colors = TextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        cursorColor = MaterialTheme.colorScheme.secondary,
        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.secondary),
        keyboardOptions = keyboardOptions,
        keyboardActions = KeyboardActions.Default,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag)
            .semantics {
                contentDescription = placeholder
                if (error != null) error(error)
            },
        decorationBox = { innerTextField ->
            TextFieldDefaults.DecorationBox(
                value = value,
                innerTextField = innerTextField,
                enabled = true,
                singleLine = true,
                visualTransformation = VisualTransformation.None,
                interactionSource = interactionSource,
                isError = error != null,
                placeholder = { SearchPlaceholder(placeholder) },
                trailingIcon = trailing,
                supportingText = error?.let { text -> { Text(text) } },
                shape = RoundedCornerShape(14.dp),
                colors = colors,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
            )
        }
    )
}
