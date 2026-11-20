package ca.cstjean.pokeledger.ui

import androidx.activity.ComponentActivity
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** A ViewModel using SavedStateHandle, like the catalogue and add-card ones. */
class SavedStateScreen(val handle: SavedStateHandle) : ViewModel()

/** What one account saved in a private ViewModel must not reach the next account. */
@RunWith(RobolectricTestRunner::class)
class PrivateSavedStateTest {
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    private fun screen(store: ViewModelStore, session: Int) =
        ViewModelProvider.create(privateViewModelOwner(activity, store, session))[
            "catalogue",
            SavedStateScreen::class.java
        ]

    @Test
    fun endingThePrivateScreens_doesNotHandTheSavedStateToTheNextSession() {
        val store = ViewModelStore()
        screen(store, session = 0).handle["criteria"] = "account A search"

        store.clear()

        assertNull(screen(store, session = 1).handle.get<String>("criteria"))
    }

    @Test
    fun withinOneSession_theSavedStateIsKept() {
        val store = ViewModelStore()
        screen(store, session = 0).handle["criteria"] = "search"

        assertEquals("search", screen(store, session = 0).handle.get<String>("criteria"))
    }
}
