package ca.cstjean.pokeledger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/** Visual themes. Eevee is the default; the other Eeveelutions (RU23) are added as new entries. */
enum class AppTheme(val light: ThemePalette, val dark: ThemePalette) {
    EEVEE(light = EeveeLight, dark = EeveeDark)
}

@Composable
fun PokeLedgerTheme(
    appTheme: AppTheme = AppTheme.EEVEE,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) {
            appTheme.dark.toColorScheme(
                dark = true
            )
        } else {
            appTheme.light.toColorScheme(dark = false)
        },
        typography = Typography,
        content = content
    )
}

internal fun ThemePalette.toColorScheme(dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = field,
        onPrimaryContainer = text,
        secondary = accent,
        onSecondary = onAccent,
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
        outline = accent,
        outlineVariant = field,
        error = error,
        onError = background
    )
}
