package ca.cstjean.pokeledger.ui.scan

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.auth.UserRole
import ca.cstjean.pokeledger.ui.home.HomeScreen
import ca.cstjean.pokeledger.ui.home.HomeTags
import ca.cstjean.pokeledger.ui.inventory.InventoryActions
import ca.cstjean.pokeledger.ui.inventory.InventoryScreen
import ca.cstjean.pokeledger.ui.inventory.InventoryTags
import ca.cstjean.pokeledger.ui.inventory.InventoryUiState
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The two places that open the scan. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class ScanEntryPointsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theHome_opensTheScan() {
        var scans = 0
        composeRule.setContent {
            PokeLedgerTheme {
                HomeScreen(
                    user = SessionUser("1", "ash", UserRole.USER),
                    onSignOut = {},
                    onOpenInventory = {},
                    onScan = { scans++ }
                )
            }
        }

        composeRule.onNodeWithTag(HomeTags.SCAN).performClick()
        assertEquals(1, scans)
    }

    @Test
    fun theInventory_opensTheScan() {
        var scans = 0
        composeRule.setContent {
            PokeLedgerTheme {
                InventoryScreen(
                    state = InventoryUiState(isLoading = false),
                    actions = InventoryActions(onScan = { scans++ })
                )
            }
        }

        composeRule.onNodeWithTag(InventoryTags.SCAN).performClick()
        assertEquals(1, scans)
    }
}
