package ca.cstjean.pokeledger.ui.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.preferences.AccountPreferences
import ca.cstjean.pokeledger.domain.preferences.AccountPreferencesRepository
import ca.cstjean.pokeledger.domain.preferences.DarkModeChange
import ca.cstjean.pokeledger.domain.preferences.LanguageChange
import ca.cstjean.pokeledger.domain.preferences.PreferencesChange
import ca.cstjean.pokeledger.ui.theme.ThemeChoice
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the theme and the language of the account on Core (P2A26E1-200), one instance per signed-in session.
 * At sign-in the account's values replace the phone's ([toApply], once); after that, each choice made on the
 * phone is sent. A choice that could not be sent stays the phone's and is sent again with the next one; the
 * last one written wins, as the contract says (no revision).
 */
@HiltViewModel
class AccountPreferencesViewModel @Inject constructor(
    private val repository: AccountPreferencesRepository
) : ViewModel() {
    private val mutableToApply = MutableStateFlow<AccountPreferences?>(null)

    /** The account's preferences to apply on the phone, once; null when there is nothing (left) to apply. */
    val toApply: StateFlow<AccountPreferences?> = mutableToApply.asStateFlow()

    // One request at a time, so the server keeps the last choice; [unsent] gathers what failed.
    private val sending = Mutex()
    private var unsent: PreferencesChange? = null

    init {
        viewModelScope.launch {
            val account = sending.withLock { repository.load() }
            // A choice made on the phone during this read is the newer one: the account's is not applied.
            if (account != null && unsent == null) mutableToApply.value = account
        }
    }

    /** The account's preferences are now on the phone. */
    fun applied() {
        mutableToApply.value = null
    }

    fun saveTheme(choice: ThemeChoice) =
        save(PreferencesChange(themeKey = choice.theme.key, dark = DarkModeChange(choice.dark)))

    fun saveLanguage(language: AppLanguage) =
        save(PreferencesChange(languageTag = LanguageChange(language.tag)))

    private fun save(change: PreferencesChange) {
        // A choice made on the phone replaces what the account would have applied.
        mutableToApply.value = null
        unsent = unsent?.then(change) ?: change
        viewModelScope.launch {
            sending.withLock { unsent?.let { send(it) } }
        }
    }

    private suspend fun send(change: PreferencesChange): AccountPreferences? {
        val saved = repository.save(change)
        if (saved != null && unsent == change) unsent = null
        return saved
    }
}
