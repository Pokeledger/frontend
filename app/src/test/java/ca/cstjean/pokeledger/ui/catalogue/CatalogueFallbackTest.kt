package ca.cstjean.pokeledger.ui.catalogue

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class CatalogueFallbackTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun nullAndBlankFields_showReadableFrenchReplacements() {
        val card = MockCards.first().copy(
            name = " ",
            extensionName = "",
            collectionNumber = null,
            rarity = null,
            finishes = emptySet(),
            mockArtworkRes = null
        )
        rule.setContent {
            PokeLedgerTheme(darkTheme = false) {
                CatalogueDetail(CatalogueDetailState(id = card.id, card = card), onRetry = {})
            }
        }
        rule.onNodeWithText("Nom de carte indisponible").assertIsDisplayed()
        rule.onNodeWithText("Image indisponible").assertIsDisplayed()
        rule.onAllNodesWithText("Indisponible").assertCountEquals(4)
    }

    @Test
    fun localFilterWithoutMatches_doesNotClaimTheLoadedCatalogueIsEmpty() {
        rule.setContent {
            PokeLedgerTheme {
                CatalogueCards(
                    state = CatalogueListState(items = listOf(MockCards.first())),
                    visible = emptyList(),
                    scroll = rememberLazyListState(),
                    onOpen = {},
                    onLoad = {}
                )
            }
        }
        rule.onNodeWithText("Aucune carte correspondante dans les pages chargées.")
            .assertIsDisplayed()
    }
}
