package ca.cstjean.pokeledger.data.profile.remote

import kotlinx.serialization.Serializable

@Serializable
data class ProfileDto(
    /** Null when the server cannot give it (the real Auth session only names the username). */
    val email: String?,
    val username: String,
    val displayName: String?,
    val bio: String?
)

@Serializable
data class UpdateProfileDto(val displayName: String?, val bio: String?)
