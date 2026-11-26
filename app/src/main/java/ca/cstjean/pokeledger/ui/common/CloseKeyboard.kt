package ca.cstjean.pokeledger.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

/**
 * [action] once the keyboard is closed and no field keeps the focus. Used by the forms that leave their screen
 * when they succeed (connexion, inscription): on a Galaxy S9 the keyboard still open while the password manager
 * offered to save the password kept the next screen squeezed above it, bottom bar included, until the app was
 * restarted.
 */
@Composable
fun closeKeyboardThen(action: () -> Unit): () -> Unit {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return {
        focus.clearFocus(force = true)
        keyboard?.hide()
        action()
    }
}
