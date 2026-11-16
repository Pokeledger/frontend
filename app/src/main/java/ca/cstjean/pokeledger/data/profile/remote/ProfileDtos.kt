package ca.cstjean.pokeledger.data.profile.remote

import kotlinx.serialization.Serializable

/** `PublicProfile` of the plan (N3): what any allowed account sees. */
@Serializable
data class PublicProfileDto(
    val id: String,
    val username: String,
    val visibility: String,
    val displayName: String = username,
    val avatarUrl: String? = null
)

/** `OwnProfile` of the plan (N3.1): the public part, the contact message and the revision. */
@Serializable
data class OwnProfileDto(
    val id: String,
    val username: String,
    val visibility: String,
    val contactMessage: String?,
    val revision: Int,
    val displayName: String = username,
    val avatarUrl: String? = null
)

/**
 * Body of `PATCH /profiles/me`. Android always sends both fields; [contactMessage] is written even when null
 * (it clears the message).
 */
@Serializable
data class UpdateProfileDto(
    val visibility: String,
    val contactMessage: String?,
    val expectedRevision: Int,
    val displayName: String? = null
)
