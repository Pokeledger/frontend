package ca.cstjean.pokeledger.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.ui.common.ScreenTitle

/** Opened from « Plus »: reads and saves the theme through [viewModel]; [onApplied] keeps it on the account. */
@Composable
fun ThemeRoute(
    viewModel: ThemeViewModel,
    onBack: () -> Unit,
    onApplied: (ThemeChoice) -> Unit = {}
) {
    val choice by viewModel.choice.collectAsStateWithLifecycle()
    val saveFailed by viewModel.saveFailed.collectAsStateWithLifecycle()
    ThemeScreen(
        current = choice,
        onApply = {
            viewModel.apply(it)
            onApplied(it)
        },
        onBack = onBack,
        saveFailed = saveFailed
    )
}

/**
 * Theme chooser from the mock-ups: a Clair/Sombre switch, the nine Eeveelutions in a 3×3 grid and
 * « Appliquer le thème ». Nothing changes until it is pressed, and nothing but the colors changes then.
 */
@Composable
fun ThemeScreen(
    current: ThemeChoice,
    onApply: (ThemeChoice) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    saveFailed: Boolean = false
) {
    val systemDark = isSystemInDarkTheme()
    var selected by rememberSaveable { mutableStateOf(current.theme) }
    var dark by rememberSaveable { mutableStateOf(current.dark ?: systemDark) }
    val applied = current.dark != null && current.theme == selected && current.dark == dark
    Column(modifier.fillMaxSize()) {
        ScreenTitle(
            stringResource(R.string.theme_title),
            onBack = onBack,
            backTag = ThemeTags.BACK
        )
        // The choices scroll; the save message and « Appliquer le thème » stay below them, always in sight
        // (a small phone hid the button under the grid).
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.theme_current, stringResource(current.theme.label)),
                style = MaterialTheme.typography.bodyMedium
            )
            ModeSwitch(dark = dark, onChange = { dark = it })
            // One group for the nine choices, so a screen reader announces them as options of one list.
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AppTheme.entries.chunked(COLUMNS).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        row.forEach { theme ->
                            ThemeOption(
                                theme = theme,
                                dark = dark,
                                selected = theme == selected,
                                onSelect = { selected = theme },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
        ApplyBar(saveFailed = saveFailed, enabled = !applied) {
            onApply(ThemeChoice(selected, dark))
        }
    }
}

// Under the choices, outside their scroll: the save message and « Appliquer le thème ».
@Composable
private fun ApplyBar(saveFailed: Boolean, enabled: Boolean, onApply: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (saveFailed) {
            Text(
                text = stringResource(R.string.theme_save_failed),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(ThemeTags.SAVE_FAILED)
            )
        }
        Button(
            onClick = onApply,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().testTag(ThemeTags.APPLY)
        ) {
            Text(stringResource(R.string.theme_apply))
        }
    }
}

@Composable
private fun ModeSwitch(dark: Boolean, onChange: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.theme_mode_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.secondary
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = !dark,
                onClick = { onChange(false) },
                label = { Text(stringResource(R.string.theme_mode_light)) },
                modifier = Modifier.weight(1f).testTag(ThemeTags.LIGHT)
            )
            FilterChip(
                selected = dark,
                onClick = { onChange(true) },
                label = { Text(stringResource(R.string.theme_mode_dark)) },
                modifier = Modifier.weight(1f).testTag(ThemeTags.DARK)
            )
        }
    }
}

@Composable
private fun ThemeOption(
    theme: AppTheme,
    dark: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(theme.label)
    val ring = MaterialTheme.colorScheme.secondary
    // As in the mock-up: the logo keeps its own circle, straight on the background; a ring marks the choice.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.selectable(
            selected = selected,
            role = Role.RadioButton,
            onClick = onSelect
        )
            .testTag(ThemeTags.option(theme))
    ) {
        Image(
            painter = painterResource(if (dark) theme.darkLogo else theme.lightLogo),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth(LOGO_WIDTH).aspectRatio(1f)
                .border(
                    width = if (selected) 3.dp else 0.dp,
                    color = if (selected) ring else Color.Transparent,
                    shape = CircleShape
                )
                .padding(if (selected) 4.dp else 0.dp)
                .clip(CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

private const val LOGO_WIDTH = 0.85f
private const val COLUMNS = 3

@Preview(showBackground = true)
@Composable
private fun ThemeScreenPreview() {
    PokeLedgerTheme {
        ThemeScreen(current = remember { ThemeChoice() }, onApply = {}, onBack = {})
    }
}
