package ca.cstjean.pokeledger.ui.more

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.auth.UserRole
import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w411dp-h2000dp")
class MoreScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theAccountCard_showsTheDisplayNameAndPhoto_andOpensTheProfile() {
        var opened = 0
        composeRule.setContent {
            PokeLedgerTheme {
                MoreScreen(
                    SessionUser("1", "Ash_Ketchum", UserRole.USER),
                    MoreActions(onSignOut = {}, onOpenProfile = { opened++ }),
                    account = OwnProfile(
                        "1",
                        "Ash_Ketchum",
                        ProfileVisibility.PUBLIC,
                        null,
                        0,
                        displayName = "Sacha",
                        avatarUrl = "file:///missing.png"
                    )
                )
            }
        }

        composeRule.onNodeWithText("Bonjour, Sacha!").assertIsDisplayed()
        composeRule.onNodeWithText("@Ash_Ketchum").assertIsDisplayed()
        composeRule.onNodeWithTag(MoreTags.AVATAR, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag(MoreTags.ACCOUNT).performClick()
        assertEquals(1, opened)
    }

    @Test
    fun theEntries_openTheirPages_includingTheThemeChooser() {
        val opened = mutableListOf<String>()
        composeRule.setContent {
            PokeLedgerTheme {
                MoreScreen(
                    SessionUser("1", "Ash_Ketchum", UserRole.ADMIN),
                    MoreActions(
                        onSignOut = { opened += "sign-out" },
                        onOpenProfile = { opened += "profile" },
                        onOpenFriends = { opened += "friends" },
                        onOpenHistory = { opened += "history" },
                        onOpenStatistics = { opened += "statistics" },
                        onOpenValuation = { opened += "valuation" },
                        onOpenTheme = { opened += "theme" }
                    )
                )
            }
        }

        composeRule.onNodeWithText("Bonjour, Ash_Ketchum!").assertIsDisplayed()
        composeRule.onNodeWithTag(MoreTags.ADMIN, useUnmergedTree = true).assertIsDisplayed()
        listOf(
            MoreTags.PROFILE,
            MoreTags.FRIENDS,
            MoreTags.HISTORY,
            MoreTags.STATISTICS,
            MoreTags.VALUATION,
            MoreTags.THEME,
            MoreTags.SIGN_OUT
        ).forEach { composeRule.onNodeWithTag(it).performScrollTo().performClick() }
        assertEquals(
            listOf("profile", "friends", "history", "statistics", "valuation", "theme", "sign-out"),
            opened
        )
        composeRule.onNodeWithText("Choisir parmi les 9 thèmes Eeveelutions").assertIsDisplayed()
        composeRule.onNodeWithTag("${MoreTags.LANGUAGE}_system").assertHasClickAction()
    }
}
