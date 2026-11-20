package ca.cstjean.pokeledger.ui.trades

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.ui.profile.ProfileRoute
import ca.cstjean.pokeledger.ui.profile.ProfileTags
import ca.cstjean.pokeledger.ui.profile.ProfileViewModel
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The panels of Amis, Profil and a public profile, driven through their buttons rather than the ViewModels. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w411dp-h2000dp")
class SocialPanelsTest {
    @get:Rule val compose = createComposeRule()
    private val api = TradeFakes()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { PokeLedgerTheme { content() } }
        compose.waitForIdle()
    }

    @Test
    fun friendCards_acceptRejectOpenAndRemove_throughTheirButtons() {
        val vm = FriendsViewModel(api)
        var opened = ""
        show { FriendsRoute(vm, {}, { opened = it }) }

        compose.onNodeWithTag(TradeTags.RECIPIENT).performTextInput("Misty")
        compose.onNodeWithTag(TradeTags.SEND).performClick()
        compose.waitForIdle()
        assertTrue("friend:Misty" in api.calls)
        compose.onNodeWithText("Demande envoyée").assertExists()

        compose.onNodeWithTag("friends_accept_request").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(FriendOutcome.ACCEPTED, vm.state.value.outcome)
        compose.onNodeWithTag("friends_reject_request").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(FriendOutcome.REJECTED, vm.state.value.outcome)

        compose.onNodeWithText("Voir le profil").performScrollTo().performClick()
        assertEquals("other", opened)
        compose.onNodeWithTag("friends_remove_other").performScrollTo().performClick()
        compose.onNodeWithTag(TradeTags.CONFIRM).performClick()
        compose.waitForIdle()
        assertEquals(FriendOutcome.REMOVED, vm.state.value.outcome)
        assertNull(vm.state.value.confirmRemove)
        compose.onNodeWithText("En attente").assertExists()
    }

    @Test
    fun tradesInSocial_haveNoSecondTitle_butKeepNewOffer() {
        val vm = TradesViewModel(api, api)
        var opened = 0
        show { TradesRoute(vm, TradesActions({}, {}, { opened++ }), embedded = true) }
        compose.onNodeWithText("Échanges").assertDoesNotExist()
        compose.runOnIdle { vm.select(TradesSection.MINE) }
        compose.onNodeWithTag(TradeTags.NEW_OFFER).performClick()
        assertEquals(1, opened)
    }

    @Test
    fun emptyFriendLists_showTheirQuietPanels() {
        api.empty = true
        val vm = FriendsViewModel(api)
        show { FriendsRoute(vm, {}, {}, embedded = true) }
        compose.onNodeWithText("Aucune demande reçue.").assertExists()
        compose.onNodeWithText("Aucun ami pour le moment.").assertExists()
        compose.onNodeWithText("Aucune demande en attente.").assertExists()
    }

    @Test
    fun publicProfile_showsNamesInItsHeader_andTheFriendButtonBecomesALabel() {
        val vm = PublicProfileViewModel(api, api)
        show { PublicProfileRoute(vm, {}) }
        compose.runOnIdle { vm.open("other") }
        compose.waitForIdle()
        compose.onNodeWithText("@Misty").assertIsDisplayed()
        compose.onNodeWithText("Ajouter en ami").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Demande envoyée").assertIsDisplayed()
    }

    @Test
    fun profileEditing_usesThePanels_andCancelReturnsToReading() {
        val vm = ProfileViewModel(api)
        show { ProfileRoute(vm, {}) }
        compose.onNodeWithText("@Ash").assertDoesNotExist()
        compose.onNodeWithTag(ProfileTags.EDIT).performScrollTo().performClick()
        compose.onNodeWithTag(ProfileTags.PUBLIC).performScrollTo().performClick()
        compose.onNodeWithTag(ProfileTags.SAVE).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("profile_saved").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(ProfileTags.EDIT).performScrollTo().performClick()
        compose.onNodeWithTag(ProfileTags.CANCEL).performScrollTo().performClick()
        compose.onNodeWithTag(ProfileTags.EDIT).assertExists()
    }
}
