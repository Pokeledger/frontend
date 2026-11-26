package ca.cstjean.pokeledger.ui.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The theme in use, read once from the phone and saved on each change, off the main thread. The new look
 * shows at once; if saving fails, [saveFailed] says it will not survive a restart. Language and data are
 * untouched.
 */
@HiltViewModel
class ThemeViewModel internal constructor(
    private val store: ThemeStore,
    private val writeDispatcher: CoroutineDispatcher
) : ViewModel() {
    // One writer at a time: the last choice applied is always the last one saved.
    @Inject
    constructor(store: ThemeStore) : this(store, Dispatchers.IO.limitedParallelism(1))

    private val _choice = MutableStateFlow(store.read())
    val choice: StateFlow<ThemeChoice> = _choice.asStateFlow()

    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    fun apply(choice: ThemeChoice) {
        _choice.value = choice
        viewModelScope.launch(writeDispatcher) { _saveFailed.value = !store.write(choice) }
    }

    /** Takes the theme kept on the account at sign-in; an unknown key keeps Évoli, like the phone's file. */
    fun adopt(themeKey: String, dark: Boolean?) {
        val choice = ThemeChoice(AppTheme.fromKey(themeKey), dark)
        if (choice != _choice.value) apply(choice)
    }
}
