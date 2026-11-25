package ca.cstjean.pokeledger.data.preferences.mock

import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockState
import ca.cstjean.pokeledger.data.common.mock.StoredProfile
import ca.cstjean.pokeledger.data.common.mock.socialIdentity
import ca.cstjean.pokeledger.data.preferences.remote.PreferencesApi
import ca.cstjean.pokeledger.data.preferences.remote.PreferencesDto
import ca.cstjean.pokeledger.data.preferences.remote.PreferencesPatchDto
import java.net.HttpURLConnection.HTTP_OK
import javax.inject.Inject
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Simulated `GET`/`PATCH /profiles/me/preferences` (docs/api/profile-contract.md), kept on the profile of the
 * signed-in account in the shared [MockServer], with Core's defaults and validation.
 */
class MockPreferencesApi @Inject constructor(json: Json, private val server: MockServer) :
    PreferencesApi {
    private val responses = MockResponses(json)

    override suspend fun preferences(): Response<PreferencesDto> = answer { _, profile ->
        Response.success(HTTP_OK, profile.toPreferences())
    }

    override suspend fun update(body: PreferencesPatchDto): Response<PreferencesDto> = answer {
            state,
            profile
        ->
        when {
            body.theme != null && body.theme !in THEMES -> responses.invalid("theme", INVALID)

            body.darkMode != null && body.darkMode !in DARK_MODES ->
                responses.invalid("darkMode", INVALID)

            body.language != null && body.language !in LANGUAGES ->
                responses.invalid("language", INVALID)

            else -> {
                val updated = profile.copy(
                    theme = body.theme ?: profile.theme,
                    darkMode = body.darkMode ?: profile.darkMode,
                    language = body.language ?: profile.language
                )
                state.social.replace(updated)
                Response.success(HTTP_OK, updated.toPreferences())
            }
        }
    }

    private suspend fun <T> answer(block: (MockState, StoredProfile) -> Response<T>): Response<T> {
        val identity = server.currentIdentity()
        return server.transaction { state ->
            val (id, username) = state.socialIdentity(identity)
                ?: return@transaction responses.error(
                    MockResponses.HTTP_UNAUTHORIZED,
                    "UNAUTHORIZED"
                )
            block(state, state.social.profileOf(id, username))
        }
    }

    private fun StoredProfile.toPreferences() = PreferencesDto(theme, darkMode, language)

    private companion object {
        const val INVALID = "INVALID_VALUE"
        val THEMES = setOf(
            "eevee",
            "vaporeon",
            "jolteon",
            "flareon",
            "espeon",
            "umbreon",
            "leafeon",
            "glaceon",
            "sylveon"
        )
        val DARK_MODES = setOf("system", "light", "dark")
        val LANGUAGES = setOf("system", "fr", "en")
    }
}
