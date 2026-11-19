package ca.cstjean.pokeledger.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.auth.SessionManager
import ca.cstjean.pokeledger.domain.auth.SessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Opens the saved session when the app starts, and renews it in the background (docs/api/auth.md). */
@HiltViewModel
class AppViewModel @Inject constructor(private val sessions: SessionManager) : ViewModel() {
    val state: StateFlow<SessionState> = sessions.state

    /** The ViewModels of the private screens: they live as long as one session, not as the activity. */
    val privateViewModels = ViewModelStore()

    /** Counts the sessions whose screens ended; scopes their saved state (see `privateViewModelOwner`). */
    var session = 0
        private set

    init {
        viewModelScope.launch {
            sessions.restore()
            // The saved session is shown at once; renewal runs behind it and, without network, is
            // simply tried again at the next launch.
            sessions.refreshIfDue()
        }
    }

    fun signOut() {
        viewModelScope.launch { sessions.signOut() }
    }

    /** Forgets the lists and forms of the session that ended, so no other account can reach them. */
    fun endPrivateScreens() {
        privateViewModels.clear()
        session++
    }

    override fun onCleared() = privateViewModels.clear()
}
