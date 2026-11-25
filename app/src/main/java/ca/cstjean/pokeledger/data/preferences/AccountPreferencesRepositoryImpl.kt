package ca.cstjean.pokeledger.data.preferences

import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.data.preferences.remote.PreferencesApi
import ca.cstjean.pokeledger.data.preferences.remote.PreferencesDto
import ca.cstjean.pokeledger.data.preferences.remote.PreferencesPatchDto
import ca.cstjean.pokeledger.domain.preferences.AccountPreferences
import ca.cstjean.pokeledger.domain.preferences.AccountPreferencesRepository
import ca.cstjean.pokeledger.domain.preferences.PreferencesChange
import javax.inject.Inject

/** Translates the account preferences to Core's words: `system` for « the phone's », `light`/`dark`, `fr`/`en`. */
class AccountPreferencesRepositoryImpl @Inject constructor(
    private val api: PreferencesApi,
    private val caller: ApiCaller
) : AccountPreferencesRepository {
    override suspend fun load(): AccountPreferences? =
        (caller.execute { api.preferences() } as? ApiOutcome.Success)?.body?.toDomain()

    override suspend fun save(change: PreferencesChange): AccountPreferences? {
        val body = PreferencesPatchDto(
            theme = change.themeKey,
            darkMode = change.dark?.let { darkModeOf(it.value) },
            language = change.languageTag?.let { it.tag ?: SYSTEM }
        )
        return (caller.execute { api.update(body) } as? ApiOutcome.Success)?.body?.toDomain()
    }

    private fun PreferencesDto.toDomain() = AccountPreferences(
        themeKey = theme,
        dark = when (darkMode) {
            DARK -> true
            LIGHT -> false
            else -> null
        },
        languageTag = language.takeUnless { it == SYSTEM }
    )

    private fun darkModeOf(dark: Boolean?) = when (dark) {
        true -> DARK
        false -> LIGHT
        null -> SYSTEM
    }

    private companion object {
        const val SYSTEM = "system"
        const val DARK = "dark"
        const val LIGHT = "light"
    }
}
