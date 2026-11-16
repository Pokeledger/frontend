package ca.cstjean.pokeledger.ui.theme

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import ca.cstjean.pokeledger.R

/**
 * Visual themes: Eevee is the default, followed by the eight other Eeveelutions (RU23). [key] is the stable
 * identifier saved on the phone; [lightLogo] and [darkLogo] are the images of the theme chooser.
 */
enum class AppTheme(
    val key: String,
    @StringRes val label: Int,
    val light: ThemePalette,
    val dark: ThemePalette,
    @DrawableRes val lightLogo: Int,
    @DrawableRes val darkLogo: Int
) {
    EEVEE(
        key = "eevee",
        label = R.string.theme_eevee,
        light = EeveeLight,
        dark = EeveeDark,
        lightLogo = R.drawable.theme_logo_evoli_light,
        darkLogo = R.drawable.theme_logo_evoli_dark
    ),
    VAPOREON(
        key = "vaporeon",
        label = R.string.theme_vaporeon,
        light = VaporeonLight,
        dark = VaporeonDark,
        lightLogo = R.drawable.theme_logo_aquali_light,
        darkLogo = R.drawable.theme_logo_aquali_dark
    ),
    JOLTEON(
        key = "jolteon",
        label = R.string.theme_jolteon,
        light = JolteonLight,
        dark = JolteonDark,
        lightLogo = R.drawable.theme_logo_voltali_light,
        darkLogo = R.drawable.theme_logo_voltali_dark
    ),
    FLAREON(
        key = "flareon",
        label = R.string.theme_flareon,
        light = FlareonLight,
        dark = FlareonDark,
        lightLogo = R.drawable.theme_logo_pyroli_light,
        darkLogo = R.drawable.theme_logo_pyroli_dark
    ),
    ESPEON(
        key = "espeon",
        label = R.string.theme_espeon,
        light = EspeonLight,
        dark = EspeonDark,
        lightLogo = R.drawable.theme_logo_mentali_light,
        darkLogo = R.drawable.theme_logo_mentali_dark
    ),
    UMBREON(
        key = "umbreon",
        label = R.string.theme_umbreon,
        light = UmbreonLight,
        dark = UmbreonDark,
        lightLogo = R.drawable.theme_logo_noctali_light,
        darkLogo = R.drawable.theme_logo_noctali_dark
    ),
    LEAFEON(
        key = "leafeon",
        label = R.string.theme_leafeon,
        light = LeafeonLight,
        dark = LeafeonDark,
        lightLogo = R.drawable.theme_logo_phyllali_light,
        darkLogo = R.drawable.theme_logo_phyllali_dark
    ),
    GLACEON(
        key = "glaceon",
        label = R.string.theme_glaceon,
        light = GlaceonLight,
        dark = GlaceonDark,
        lightLogo = R.drawable.theme_logo_givrali_light,
        darkLogo = R.drawable.theme_logo_givrali_dark
    ),
    SYLVEON(
        key = "sylveon",
        label = R.string.theme_sylveon,
        light = SylveonLight,
        dark = SylveonDark,
        lightLogo = R.drawable.theme_logo_nymphali_light,
        darkLogo = R.drawable.theme_logo_nymphali_dark
    );

    companion object {
        /** The theme saved under [key], or Eevee when the key is missing or unknown. */
        fun fromKey(key: String?): AppTheme = entries.firstOrNull { it.key == key } ?: EEVEE
    }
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
