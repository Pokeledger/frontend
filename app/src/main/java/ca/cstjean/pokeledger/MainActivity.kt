package ca.cstjean.pokeledger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import ca.cstjean.pokeledger.ui.AppNavigation
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PokeLedgerTheme {
                AppNavigation()
            }
        }
    }
}
