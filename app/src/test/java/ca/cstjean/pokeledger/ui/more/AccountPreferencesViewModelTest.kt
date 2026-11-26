package ca.cstjean.pokeledger.ui.more

import ca.cstjean.pokeledger.domain.preferences.AccountPreferences
import ca.cstjean.pokeledger.domain.preferences.AccountPreferencesRepository
import ca.cstjean.pokeledger.domain.preferences.DarkModeChange
import ca.cstjean.pokeledger.domain.preferences.LanguageChange
import ca.cstjean.pokeledger.domain.preferences.PreferencesChange
import ca.cstjean.pokeledger.ui.theme.AppTheme
import ca.cstjean.pokeledger.ui.theme.ThemeChoice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountPreferencesViewModelTest {
    private val account = AccountPreferences("umbreon", true, "en")

    private class FakeRepository : AccountPreferencesRepository {
        var loaded = CompletableDeferred<AccountPreferences?>()
        var failSaves = false
        val saves = mutableListOf<PreferencesChange>()

        override suspend fun load(): AccountPreferences? = loaded.await()

        override suspend fun save(change: PreferencesChange): AccountPreferences? {
            saves += change
            return if (failSaves) null else AccountPreferences("eevee", null, null)
        }
    }

    private val repository = FakeRepository()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun atSignIn_theAccountsPreferencesAreAppliedOnce() = runTest {
        val viewModel = AccountPreferencesViewModel(repository)
        repository.loaded.complete(account)
        advanceUntilIdle()

        assertEquals(account, viewModel.toApply.value)
        viewModel.applied()
        assertNull(viewModel.toApply.value)
    }

    @Test
    fun anUnreadableAccountKeepsThePhonesPreferences() = runTest {
        val viewModel = AccountPreferencesViewModel(repository)
        repository.loaded.complete(null)
        advanceUntilIdle()

        assertNull(viewModel.toApply.value)
    }

    @Test
    fun aChoiceMadeDuringTheReadWinsOverTheAccount() = runTest {
        val viewModel = AccountPreferencesViewModel(repository)
        advanceUntilIdle()
        viewModel.saveTheme(ThemeChoice(AppTheme.fromKey("sylveon"), false))
        repository.loaded.complete(account)
        advanceUntilIdle()

        assertNull(viewModel.toApply.value)
        assertEquals(
            PreferencesChange(themeKey = "sylveon", dark = DarkModeChange(false)),
            repository.saves.single()
        )
    }

    @Test
    fun aChoiceThatCouldNotBeSentGoesWithTheNextOne() = runTest {
        repository.loaded.complete(null)
        val viewModel = AccountPreferencesViewModel(repository)
        advanceUntilIdle()
        repository.failSaves = true
        viewModel.saveTheme(ThemeChoice(AppTheme.fromKey("flareon"), null))
        advanceUntilIdle()
        repository.failSaves = false
        viewModel.saveLanguage(AppLanguage.ENGLISH)
        advanceUntilIdle()

        assertEquals(
            PreferencesChange(
                themeKey = "flareon",
                dark = DarkModeChange(null),
                languageTag = LanguageChange("en")
            ),
            repository.saves.last()
        )
    }
}
