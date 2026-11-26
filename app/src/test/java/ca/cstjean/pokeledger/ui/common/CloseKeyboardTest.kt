package ca.cstjean.pokeledger.ui.common

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CloseKeyboardTest {
    @get:Rule
    val rule = createComposeRule()

    private class Keyboard : SoftwareKeyboardController {
        val events = mutableListOf<String>()
        override fun show() {
            events += "show"
        }

        override fun hide() {
            events += "hide"
        }
    }

    @Test
    fun theKeyboardIsClosed_beforeTheActionRuns() {
        val keyboard = Keyboard()
        rule.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                Button(
                    onClick = closeKeyboardThen { keyboard.events += "submit" },
                    modifier = Modifier.testTag("submit")
                ) { Text("OK") }
            }
        }

        rule.onNodeWithTag("submit").performClick()

        assertEquals(listOf("hide", "submit"), keyboard.events)
    }
}
