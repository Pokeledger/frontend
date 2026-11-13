package ca.cstjean.pokeledger.ui

import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable

/**
 * The system back of a screen test: the screens have no « Retour » button (P2A26E1-152), Android's back
 * (gesture or button) leaves them. [Provide] wraps the content and remembers the activity that shows it;
 * [press] is a back gesture on that activity.
 */
class TestBack {
    private var owner: OnBackPressedDispatcherOwner? = null

    @Composable
    fun Provide(content: @Composable () -> Unit) {
        owner = LocalOnBackPressedDispatcherOwner.current
        content()
    }

    fun press() = checkNotNull(owner).onBackPressedDispatcher.onBackPressed()

    /** Whether something on screen still takes the back (a picker to close, a step to undo). */
    fun isHandled(): Boolean = checkNotNull(owner).onBackPressedDispatcher.hasEnabledCallbacks()
}
