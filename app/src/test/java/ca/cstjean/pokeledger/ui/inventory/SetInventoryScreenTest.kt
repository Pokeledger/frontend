package ca.cstjean.pokeledger.ui.inventory

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en-w411dp-h2000dp")
class SetInventoryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val holo = Possession("p1", card(), Finish.HOLO, 1)
    private val normal = Possession("p2", card(), Finish.NORMAL, 1)
    private val other = Possession("p3", card("jolteon", "Jolteon"), Finish.NORMAL, 1)

    private fun show(
        state: SetInventoryUiState,
        actions: SetInventoryActions = SetInventoryActions(),
        dark: Boolean = false
    ) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) { SetInventoryScreen(state, actions) }
        }
    }

    private fun loaded(vararg items: Possession) = SetInventoryUiState(
        setKey = "sv3pt5",
        setName = "151",
        items = items.toList(),
        isLoading = false
    )

    @Test
    fun loading_isAnnounced_underTheNameOfTheExtension() {
        show(SetInventoryUiState(setKey = "sv3pt5", setName = "151"))

        composeRule.onNodeWithText("151").assertIsDisplayed()
        composeRule.onNodeWithTag(SetInventoryTags.LOADING).assertIsDisplayed()
    }

    @Test
    fun theCardsOfTheExtension_areAGrid_andOpenTheirDetail() {
        var opened: OwnedCard? = null
        show(
            loaded(holo, normal, other),
            SetInventoryActions(onOpenCard = {
                opened = it
            }),
            dark = true
        )

        composeRule.onNodeWithTag(SetInventoryTags.GRID).assertIsDisplayed()
        composeRule.onNodeWithText("2 (Normale ×1, Holo ×1)").assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.card("jolteon")).assertIsDisplayed()
        composeRule.onNodeWithTag(InventoryTags.card("eevee")).performClick()

        assertEquals(2, opened?.total)
    }

    @Test
    fun thePersonalCards_haveTheirOwnTitle() {
        show(
            SetInventoryUiState(
                setKey = "personal",
                setName = null,
                isLoading = false,
                items = listOf(holo)
            )
        )

        composeRule.onNodeWithText("Cartes personnelles").assertIsDisplayed()
    }

    @Test
    fun backGoesBack() {
        var back = 0
        show(loaded(holo), SetInventoryActions(onBack = { back++ }))

        composeRule.onNodeWithTag(SetInventoryTags.BACK).performClick()

        assertEquals(1, back)
    }

    @Test
    fun anExtensionWithNoCardLeft_isExplained() {
        show(loaded())

        composeRule.onNodeWithTag(SetInventoryTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Vous ne possédez plus de carte de cette extension."
        ).assertIsDisplayed()
    }

    @Test
    fun anError_isNotTheEmptyState_andCanBeRetried() {
        var retries = 0
        show(
            loaded().copy(failure = RequestFailure.NETWORK),
            SetInventoryActions(onRetry = { retries++ })
        )

        composeRule.onNodeWithTag(SetInventoryTags.ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(SetInventoryTags.RETRY).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun moreCards_areReadAPageAtATime_andAFailureIsShownUnderTheGrid() {
        var more = 0
        show(
            loaded(holo).copy(hasMore = true, failure = RequestFailure.SERVER),
            SetInventoryActions(onLoadMore = { more++ })
        )

        composeRule.onNodeWithText(
            "Une erreur est survenue sur le serveur. Réessayez plus tard."
        ).assertExists()
        composeRule.onNodeWithTag(SetInventoryTags.MORE).performClick()
        assertEquals(1, more)
    }
}
