package ca.cstjean.pokeledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.domain.auth.SessionState
import ca.cstjean.pokeledger.domain.auth.SignOutReason
import ca.cstjean.pokeledger.ui.home.HomeScreen
import ca.cstjean.pokeledger.ui.login.ForgotPasswordScreen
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

        is SessionState.SignedOut ->
            SignedOutFlow(sessionLost = current.reason == SignOutReason.SESSION_LOST)

        is SessionState.SignedIn -> HomeScreen(user = current.user, onSignOut = viewModel::signOut)
    }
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
    BackHandler(enabled = screen != PublicScreen.LOGIN) { screen = PublicScreen.LOGIN }
    when (screen) {
        PublicScreen.LOGIN -> LoginRoute(
            sessionLost = sessionLost,
            prefilledIdentifier = createdEmail,
            onForgotPassword = { screen = PublicScreen.FORGOT_PASSWORD },
            onCreateAccount = { screen = PublicScreen.REGISTER },
            viewModel = hiltViewModel<LoginViewModel>(key = "login-$visit")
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
            ForgotPasswordScreen(onBack = { screen = PublicScreen.LOGIN })
    }
}
