package ca.cstjean.pokeledger.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import ca.cstjean.pokeledger.domain.auth.FakeSessionStore
import ca.cstjean.pokeledger.domain.auth.MutableClock
import ca.cstjean.pokeledger.domain.auth.SessionManager
import ca.cstjean.pokeledger.ui.register.FakeAuthRepository
import kotlin.reflect.KClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Before
import org.junit.Test

/** The ViewModels of the private screens end with the session that created them. */
@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelScopeTest {
    private class Screen : ViewModel() {
        var cleared = 0

        override fun onCleared() {
            cleared++
        }
    }

    private val factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T =
            Screen() as T
    }

    @Before
    fun setUp() = Dispatchers.setMain(Dispatchers.Unconfined)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun endingThePrivateScreens_clearsTheirViewModels_andTheNextSessionGetsNewOnes() {
        val sessions =
            SessionManager(
                FakeSessionStore(),
                FakeAuthRepository(),
                MutableClock(),
                Dispatchers.Unconfined
            )
        val app = AppViewModel(sessions)
        val provider = ViewModelProvider.create(app.privateViewModels, factory)
        val first = provider["inventory", Screen::class]

        app.endPrivateScreens()

        assertEquals(1, first.cleared)
        assertNotSame(first, provider["inventory", Screen::class])
    }
}
