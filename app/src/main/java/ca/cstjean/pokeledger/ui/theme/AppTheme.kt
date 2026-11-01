package ca.cstjean.pokeledger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable

/** Visual themes. Eevee is the default; the other Eeveelutions (RU23) are added as new entries. */
enum class AppTheme(val light: ThemePalette, val dark: ThemePalette) {
    EEVEE(light = EeveeLight, dark = EeveeDark)
}

// Thin wrapper around MaterialTheme: it recomposes with its caller instead of on its own.
@Composable
@NonRestartableComposable
fun PokeLedgerTheme(
    appTheme: AppTheme = AppTheme.EEVEE,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) appTheme.dark else appTheme.light
    MaterialTheme(
        colorScheme = palette.toColorScheme(dark = darkTheme),
        typography = Typography,
        content = content
    )
}

// primary fills buttons with the mock-up accent; secondary carries the readable accent for text and
// focus marks (text buttons, focused field label, cursor and indicator).
internal fun ThemePalette.toColorScheme(dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = field,
        onPrimaryContainer = text,
        secondary = accentText,
        onSecondary = background,
        secondaryContainer = field,
        onSecondaryContainer = text,
        background = background,
        onBackground = text,
        surface = background,
        onSurface = text,
        surfaceVariant = field,
        onSurfaceVariant = textMuted,
        surfaceContainerLowest = background,
        surfaceContainerLow = panel,
        surfaceContainer = panel,
        surfaceContainerHigh = panel,
        surfaceContainerHighest = field,
        outline = accentText,
        outlineVariant = field,
        error = error,
        onError = background
    )
}
