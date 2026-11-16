package ca.cstjean.pokeledger.data.theme

import android.content.SharedPreferences
import ca.cstjean.pokeledger.ui.theme.AppTheme
import ca.cstjean.pokeledger.ui.theme.ThemeChoice
import ca.cstjean.pokeledger.ui.theme.ThemeStore
import javax.inject.Inject

/** Saves the theme in private preferences, apart from the session: signing out never resets it. */
class PreferencesThemeStore @Inject constructor(private val preferences: SharedPreferences) :
    ThemeStore {
    override fun read(): ThemeChoice = ThemeChoice(
        theme = AppTheme.fromKey(preferences.getString(KEY_THEME, null)),
        dark = if (preferences.contains(KEY_DARK)) preferences.getBoolean(KEY_DARK, false) else null
    )

    override fun write(choice: ThemeChoice): Boolean = preferences.edit().apply {
        putString(KEY_THEME, choice.theme.key)
        if (choice.dark == null) remove(KEY_DARK) else putBoolean(KEY_DARK, choice.dark)
    }.commit()

    companion object {
        const val FILE_NAME = "pokeledger_theme"
        private const val KEY_THEME = "theme"
        private const val KEY_DARK = "dark"
    }
}
