package ca.cstjean.pokeledger.domain.preferences

/**
 * The display preferences kept on the account (Core `GET`/`PATCH /profiles/me/preferences`, P2A26E1-200), so they
 * follow the user to another phone. [themeKey] is an Eeveelution key (`AppTheme.key`), [dark] null means the
 * phone's mode, [languageTag] null means the phone's language (`fr` or `en` otherwise).
 */
data class AccountPreferences(val themeKey: String, val dark: Boolean?, val languageTag: String?)

/** The fields to change; a null field is left as it is on the server. */
data class PreferencesChange(
    val themeKey: String? = null,
    val dark: DarkModeChange? = null,
    val languageTag: LanguageChange? = null
) {
    /** Applies [later] over this change: the field sent last wins. */
    fun then(later: PreferencesChange) = PreferencesChange(
        themeKey = later.themeKey ?: themeKey,
        dark = later.dark ?: dark,
        languageTag = later.languageTag ?: languageTag
    )
}

/** A dark mode to send: [value] null is the phone's mode. */
data class DarkModeChange(val value: Boolean?)

/** A language to send: [tag] null is the phone's language. */
data class LanguageChange(val tag: String?)

interface AccountPreferencesRepository {
    /** The preferences of the account, or null when they could not be read. */
    suspend fun load(): AccountPreferences?

    /** Sends [change]; the preferences the server now holds, or null when it did not take them. */
    suspend fun save(change: PreferencesChange): AccountPreferences?
}
