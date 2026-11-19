package ca.cstjean.pokeledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import ca.cstjean.pokeledger.domain.auth.SessionState
import ca.cstjean.pokeledger.domain.auth.SignOutReason
import ca.cstjean.pokeledger.ui.login.ForgotPasswordRoute
import ca.cstjean.pokeledger.ui.login.ForgotPasswordViewModel
import ca.cstjean.pokeledger.ui.login.LoginRoute
import ca.cstjean.pokeledger.ui.login.LoginViewModel
import ca.cstjean.pokeledger.ui.register.RegisterRoute
import ca.cstjean.pokeledger.ui.register.RegisterViewModel
import java.util.UUID

/** Screens reachable without a session. */
private enum class PublicScreen { LOGIN, REGISTER, FORGOT_PASSWORD }

/**
 * Chooses what the user can see from the session alone. The private screens are not in a back stack:
 * once the session ends, nothing leads back to them, and from the sign-in screen "back" leaves the app.
 */
@Composable
fun AppRoot(viewModel: AppViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val current = state) {
        SessionState.Restoring -> RestoringScreen()

        is SessionState.SignedOut -> {
            // After the private screens have left the composition.
            LaunchedEffect(Unit) { viewModel.endPrivateScreens() }
            SignedOutFlow(sessionLost = current.reason == SignOutReason.SESSION_LOST)
        }

        is SessionState.SignedIn -> PrivateViewModels(viewModel.privateViewModels) {
            PrivateNavigation(user = current.user, onSignOut = viewModel::signOut)
        }
    }
}

/** Creates the ViewModels of [content] in [store], with the activity's Hilt factory and saved state. */
@Composable
private fun PrivateViewModels(store: ViewModelStore, content: @Composable () -> Unit) {
    val parent = requireNotNull(LocalViewModelStoreOwner.current)
    val owner = remember(parent, store) {
        val defaults = parent as HasDefaultViewModelProviderFactory
        object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory by defaults {
            override val viewModelStore = store
        }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}

@Composable
private fun RestoringScreen() {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().testTag(AppTags.RESTORING)
        ) {
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun SignedOutFlow(sessionLost: Boolean) {
    var screen by rememberSaveable { mutableStateOf(PublicScreen.LOGIN) }
    // Email of the account just created, to prefill the sign-in form.
    var createdEmail by rememberSaveable { mutableStateOf("") }
    // A new key per sign-out, so the forms start empty instead of showing the previous user's input.
    val visit = rememberSaveable { UUID.randomUUID().toString() }
    var recoveryVisit by rememberSaveable { mutableStateOf("") }
    var loginVisit by rememberSaveable { mutableStateOf(visit) }
    BackHandler(enabled = screen != PublicScreen.LOGIN) { screen = PublicScreen.LOGIN }
    when (screen) {
        PublicScreen.LOGIN -> LoginRoute(
            sessionLost = sessionLost,
            prefilledIdentifier = createdEmail,
            onForgotPassword = {
                recoveryVisit = UUID.randomUUID().toString()
                screen = PublicScreen.FORGOT_PASSWORD
            },
            onCreateAccount = { screen = PublicScreen.REGISTER },
            viewModel = hiltViewModel<LoginViewModel>(key = "login-$loginVisit")
        )

        PublicScreen.REGISTER -> RegisterRoute(
            onRegistered = {
                createdEmail = it
                screen = PublicScreen.LOGIN
            },
            onSignIn = { screen = PublicScreen.LOGIN },
            viewModel = hiltViewModel<RegisterViewModel>(key = "register-$visit")
        )

        PublicScreen.FORGOT_PASSWORD ->
            ForgotPasswordRoute(
                onBack = { screen = PublicScreen.LOGIN },
                onRecovered = {
                    createdEmail = it
                    loginVisit = UUID.randomUUID().toString()
                    screen = PublicScreen.LOGIN
                },
                viewModel = hiltViewModel<ForgotPasswordViewModel>(key = "recovery-$recoveryVisit")
            )
    }
}
