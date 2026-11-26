package ca.cstjean.pokeledger

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.domain.catalog.PrintedTotalRepository
import ca.cstjean.pokeledger.ui.AppRoot
import ca.cstjean.pokeledger.ui.common.LocalPrintedTotals
import ca.cstjean.pokeledger.ui.more.AppLanguages
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import ca.cstjean.pokeledger.ui.theme.ThemeChoice
import ca.cstjean.pokeledger.ui.theme.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val themeViewModel: ThemeViewModel by viewModels()

    // Printed totals the app counts itself while Core has none (P2A26E1-208).
    @Inject lateinit var printedTotals: PrintedTotalRepository

    // The language chosen in Plus › Langue (Android 12; later the system applies it).
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguages.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Before the first frame: the saved theme paints the window, so no other color shows first.
        val systemDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        val saved = themeViewModel.choice.value
        paintWindow(saved, saved.isDark(systemDark))
        setContent {
            val choice by themeViewModel.choice.collectAsStateWithLifecycle()
            val dark = choice.isDark(isSystemInDarkTheme())
            // The system bars follow the chosen mode, not the phone's: icons stay visible on either background.
            DisposableEffect(choice, dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) {
                        dark
                    },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark }
                )
                paintWindow(choice, dark)
                onDispose {}
            }
            PokeLedgerTheme(appTheme = choice.theme, darkTheme = dark) {
                CompositionLocalProvider(LocalPrintedTotals provides printedTotals) { AppRoot() }
            }
        }
    }

    private fun paintWindow(choice: ThemeChoice, dark: Boolean) {
        val palette = if (dark) choice.theme.dark else choice.theme.light
        window.setBackgroundDrawable(ColorDrawable(palette.background.toArgb()))
    }

    private companion object {
        // The values `enableEdgeToEdge` uses by default for the navigation bar.
        val LIGHT_SCRIM = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
    }
}
