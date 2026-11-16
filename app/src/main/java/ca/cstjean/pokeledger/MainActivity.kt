package ca.cstjean.pokeledger

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import ca.cstjean.pokeledger.ui.AppRoot
import ca.cstjean.pokeledger.ui.more.AppLanguages
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    // A4: the language chosen in Plus › Langue (Android 12; later the system applies it).
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguages.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PokeLedgerTheme {
                AppRoot()
            }
        }
    }
}
