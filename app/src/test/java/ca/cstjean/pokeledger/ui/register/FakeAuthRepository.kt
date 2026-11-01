package ca.cstjean.pokeledger.ui.register

import ca.cstjean.pokeledger.domain.auth.AuthRepository
import ca.cstjean.pokeledger.domain.auth.RegisterResult
import ca.cstjean.pokeledger.domain.auth.RegistrationForm
import kotlinx.coroutines.CompletableDeferred

/** Repository whose answer is released by the test, to observe the loading state. */
class FakeAuthRepository : AuthRepository {
    val forms = mutableListOf<RegistrationForm>()
    private var pending = CompletableDeferred<RegisterResult>()

    override suspend fun register(form: RegistrationForm): RegisterResult {
        forms += form
        return pending.await()
    }

    fun answer(result: RegisterResult) {
        pending.complete(result)
        pending = CompletableDeferred()
    }
}
