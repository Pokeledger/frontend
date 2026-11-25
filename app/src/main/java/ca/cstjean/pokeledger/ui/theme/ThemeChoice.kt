package ca.cstjean.pokeledger.ui.theme

/**
 * The look chosen by the user: a [theme] and a [dark] mode. A null [dark] means "no choice yet": the
 * system mode applies, as before themes could be chosen.
 */
data class ThemeChoice(val theme: AppTheme = AppTheme.EEVEE, val dark: Boolean? = null) {
    /** The mode to draw, and to set the system bar icons for: the chosen one, else the phone's. */
    fun isDark(systemDark: Boolean): Boolean = dark ?: systemDark
}

/** Keeps the [ThemeChoice] on this phone; the account keeps it too (AccountPreferencesViewModel). */
interface ThemeStore {
    /** Read once at startup: the first frame needs the theme. The file is tiny. */
    fun read(): ThemeChoice

    /** Saves [choice] and tells whether it reached the disk. Slow: never call it from the main thread. */
    fun write(choice: ThemeChoice): Boolean
}
