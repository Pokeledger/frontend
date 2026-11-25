package ca.cstjean.pokeledger.data.preferences.remote

import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH

/**
 * `theme`: an Eeveelution key; `darkMode`: `system`, `light` or `dark`; `language`: `system`, `fr` or `en`. Core
 * answers its defaults (`eevee`, `system`, `system`) for an account that never saved any.
 */
@Serializable
data class PreferencesDto(val theme: String, val darkMode: String, val language: String)

/** A partial change: only the fields given are sent (the JSON default omits the null ones). */
@Serializable
data class PreferencesPatchDto(
    val theme: String? = null,
    val darkMode: String? = null,
    val language: String? = null
)

/** Display preferences of the account on Core (docs/api/profile-contract.md, P2A26E1-200). No revision. */
interface PreferencesApi {
    @GET("profiles/me/preferences")
    suspend fun preferences(): Response<PreferencesDto>

    @PATCH("profiles/me/preferences")
    suspend fun update(@Body body: PreferencesPatchDto): Response<PreferencesDto>
}
