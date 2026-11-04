package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogueNavigationTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun bottomBar_reservesSpaceForAndroidNavigationButtons() {
        rule.setContent {
            PokeLedgerTheme {
                CatalogueNavigationPlaceholder(navigationInsets = WindowInsets(bottom = 24.dp))
            }
        }
        rule.onNode(isRoot()).assertHeightIsEqualTo(96.dp)
    }

    @Test
    fun bottomBar_preservesMockHeightWithoutSystemInsets() {
        rule.setContent {
            PokeLedgerTheme {
                CatalogueNavigationPlaceholder(navigationInsets = WindowInsets(bottom = 0.dp))
            }
        }
        rule.onNode(isRoot()).assertHeightIsEqualTo(72.dp)
    }

    @Test
    fun catalogue_usesItsDefaultViewModelsAndVisit() {
        rule.setContent { PokeLedgerTheme { CatalogueScreen() } }
        rule.onNodeWithText("Catalogue").assertIsDisplayed()
    }

    @Test
    fun bottomBar_acceptsTheSystemNavigationInsetsByDefault() {
        rule.setContent { PokeLedgerTheme { CatalogueNavigationPlaceholder() } }
        rule.onNode(isRoot()).assertExists()
    }
}
