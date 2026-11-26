package ca.cstjean.pokeledger.ui.register

import ca.cstjean.pokeledger.domain.auth.AuthRepository
import ca.cstjean.pokeledger.domain.auth.DeleteAccountResult
import ca.cstjean.pokeledger.domain.auth.LoginForm
import ca.cstjean.pokeledger.domain.auth.LoginResult
import ca.cstjean.pokeledger.domain.auth.RefreshResult
import ca.cstjean.pokeledger.domain.auth.RegisterResult
import ca.cstjean.pokeledger.domain.auth.RegistrationForm
import kotlinx.coroutines.CompletableDeferred

/** Repository whose answers are released by the test, to observe the loading states. */
class FakeAuthRepository : AuthRepository {
    val forms = mutableListOf<RegistrationForm>()
    private var pending = CompletableDeferred<RegisterResult>()

    val logins = mutableListOf<LoginForm>()
    private var pendingLogin = CompletableDeferred<LoginResult>()

    /** Answer of [refresh]; the tokens it was asked about are in [refreshed]. */
    var refreshResult: RefreshResult = RefreshResult.Unavailable
    val refreshed = mutableListOf<String>()

    /** Failure thrown by [logout], to check that signing out never depends on it. */
    var logoutFailure: Exception? = null
    val loggedOut = mutableListOf<String>()

    override suspend fun register(form: RegistrationForm): RegisterResult {
        forms += form
        return pending.await()
    }

    fun answer(result: RegisterResult) {
        pending.complete(result)
        pending = CompletableDeferred()
    }

    override suspend fun login(form: LoginForm): LoginResult {
        logins += form
        return pendingLogin.await()
    }

    fun answerLogin(result: LoginResult) {
        pendingLogin.complete(result)
        pendingLogin = CompletableDeferred()
    }

    override suspend fun refresh(token: String): RefreshResult {
        refreshed += token
        return refreshResult
    }

    override suspend fun logout(token: String) {
        loggedOut += token
        logoutFailure?.let { throw it }
    }

    /** Answer of [deleteAccount]; the tokens and passwords it was given are in [deletions]. */
    var deleteResult: DeleteAccountResult = DeleteAccountResult.Deleted
    val deletions = mutableListOf<Pair<String, String>>()

    override suspend fun deleteAccount(token: String, password: String): DeleteAccountResult {
        deletions += token to password
        return deleteResult
    }
}
