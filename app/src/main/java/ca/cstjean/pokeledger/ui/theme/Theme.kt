package ca.cstjean.pokeledger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors =
    lightColorScheme(
        primary = EeveeBrown,
        secondary = EeveeCream,
        onSecondary = EeveeBrownDeep
    )

private val DarkColors =
    darkColorScheme(
        primary = EeveeBrownDark,
        secondary = EeveeCreamDark,
        onSecondary = EeveeCream
    )

@Composable
fun PokeLedgerTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content
    )
}
