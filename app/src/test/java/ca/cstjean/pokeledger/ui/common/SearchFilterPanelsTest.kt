package ca.cstjean.pokeledger.ui.common

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchFilterPanelsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun invalidNumbersCannotApply_andAValidNumberCanBeCleared() {
        val selected = mutableListOf<Int?>()
        compose.setContent { PokeLedgerTheme { PokemonNumberForm(null) { selected += it } } }
        val field = compose.onNodeWithTag("${FilterTags.POKEMON}_input")
        val apply = compose.onNodeWithTag("${FilterTags.POKEMON}_apply")
        apply.assertIsNotEnabled()
        for (invalid in listOf("0", "1026", "abc", "999999999999")) {
            field.performTextReplacement(invalid)
            apply.assertIsNotEnabled()
        }
        field.performTextReplacement("0133")
        apply.performClick()
        assertEquals(listOf(133), selected)
        compose.onNodeWithTag("${FilterTags.POKEMON}_all").performClick()
        assertNull(selected.last())
    }
}
