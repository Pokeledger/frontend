package ca.cstjean.pokeledger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors =
    lightColorScheme(
        primary = EeveeAccent,
        onPrimary = EeveeText,
        secondary = EeveeField,
        onSecondary = EeveeText,
        background = EeveeBackground,
        onBackground = EeveeText,
        surface = EeveeBackground,
        onSurface = EeveeText,
        surfaceVariant = EeveePanel,
        onSurfaceVariant = EeveeText,
        outlineVariant = EeveePanel
    )

private val DarkColors =
    darkColorScheme(
        primary = EeveeAccentDark,
        onPrimary = EeveeTextDark,
        secondary = EeveeFieldDark,
        onSecondary = EeveeTextDark,
        background = EeveeBackgroundDark,
        onBackground = EeveeTextDark,
        surface = EeveeBackgroundDark,
        onSurface = EeveeTextDark,
        surfaceVariant = EeveePanelDark,
        onSurfaceVariant = EeveeTextDark,
        outlineVariant = EeveePanelDark
    )

@Composable
fun PokeLedgerTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content
    )
}
