package ca.cstjean.pokeledger.ui.theme

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-notnight")
class ThemeScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private fun show(
        current: ThemeChoice = ThemeChoice(),
        saveFailed: Boolean = false,
        onApply: (ThemeChoice) -> Unit = {}
    ) {
        rule.setContent {
            PokeLedgerTheme { ThemeScreen(current, onApply, onBack = {}, saveFailed = saveFailed) }
        }
    }

    @Test
    fun showsTheNineThemesWithFrenchNames() {
        show()

        listOf(
            "Évoli", "Aquali", "Voltali", "Pyroli", "Mentali",
            "Noctali", "Phyllali", "Givrali", "Nymphali"
        ).forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithTag(ThemeTags.option(AppTheme.EEVEE)).assertIsSelected()
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h640dp-notnight")
    fun onASmallPhone_applyIsInSightWithoutScrolling() {
        show(saveFailed = true)

        rule.onNodeWithTag(ThemeTags.APPLY).assertIsDisplayed()
        rule.onNodeWithTag(ThemeTags.SAVE_FAILED).assertIsDisplayed()
    }

    @Test
    fun apply_sendsTheChosenThemeAndMode() {
        var applied: ThemeChoice? = null
        show(onApply = { applied = it })

        rule.onNodeWithTag(ThemeTags.option(AppTheme.VAPOREON)).performClick()
        rule.onNodeWithTag(ThemeTags.DARK).performClick()
        rule.onNodeWithTag(ThemeTags.APPLY).performClick()

        assertEquals(ThemeChoice(AppTheme.VAPOREON, true), applied)
    }

    @Test
    fun nothingChangesBeforeApply() {
        var applied: ThemeChoice? = null
        show(onApply = { applied = it })

        rule.onNodeWithTag(ThemeTags.option(AppTheme.SYLVEON)).performClick()

        assertEquals(null, applied)
        rule.onNodeWithTag(ThemeTags.APPLY).assertIsEnabled()
    }

    @Test
    fun applyIsDisabledWhenTheChoiceIsAlreadyInUse() {
        show(current = ThemeChoice(AppTheme.GLACEON, false))

        rule.onNodeWithTag(ThemeTags.option(AppTheme.GLACEON)).assertIsSelected()
        rule.onNodeWithTag(ThemeTags.APPLY).assertIsNotEnabled()
    }

    @Test
    fun saveFailure_isShownOnlyWhenSavingFailed() {
        show(saveFailed = true)
        rule.onNodeWithTag(ThemeTags.SAVE_FAILED).assertExists()
    }

    @Test
    fun noSaveFailureMessage_byDefault() {
        show()
        rule.onNodeWithTag(ThemeTags.SAVE_FAILED).assertDoesNotExist()
    }
}
