package ca.cstjean.pokeledger.domain.profile

/**
 * Who may see a profile (N3.1, docs/api/profile-contract.md). [PRIVATE], the default, shows it and its trade offers to
 * the friends of the account only; [PUBLIC] shows them to every account.
 */
enum class ProfileVisibility(val apiValue: String) {
    PUBLIC("public"),
    PRIVATE("private");

    companion object {
        fun fromApi(value: String?): ProfileVisibility? =
            entries.firstOrNull { it.apiValue == value }
    }
}

/** What another account may see of a profile (`PublicProfile`): never the contact message. */
data class PublicProfile(
    val id: String,
    val username: String,
    val visibility: ProfileVisibility,
    val displayName: String = username,
    val avatarUrl: String? = null
)

/**
 * The profile of the signed-in account (`OwnProfile`). [contactMessage] is given by the user to reach them
 * after an accepted trade, and only shown to the participants of such a trade. [revision] guards the changes
 * made from two phones.
 */
data class OwnProfile(
    val id: String,
    val username: String,
    val visibility: ProfileVisibility,
    val contactMessage: String?,
    val revision: Int,
    val displayName: String = username,
    val avatarUrl: String? = null
)

/** The fields being edited; an empty [contactMessage] clears it. */
data class ProfileDraft(
    val visibility: ProfileVisibility,
    val contactMessage: String,
    val displayName: String? = null
)

enum class ProfileField { CONTACT_MESSAGE, DISPLAY_NAME }

enum class ProfileFieldError { TOO_LONG }

sealed interface ProfileLoadResult {
    data class Success(val profile: OwnProfile) : ProfileLoadResult
    data object NetworkError : ProfileLoadResult
    data object SessionExpired : ProfileLoadResult
    data object ServerError : ProfileLoadResult
}

sealed interface ProfileSaveResult {
    data class Success(val profile: OwnProfile) : ProfileSaveResult

    /** `400 VALIDATION_FAILED`: nothing was changed. */
    data object Rejected : ProfileSaveResult

    /** `409 REVISION_CONFLICT`: changed meanwhile (another phone); read it again before editing. */
    data object Conflict : ProfileSaveResult
    data object NetworkError : ProfileSaveResult
    data object SessionExpired : ProfileSaveResult
    data object ServerError : ProfileSaveResult
}

sealed interface PublicProfileResult {
    data class Success(val profile: PublicProfile) : PublicProfileResult

    /** `404 PROFILE_NOT_FOUND`: unknown, or private and not a friend. Nothing of it is shown. */
    data object NotFound : PublicProfileResult
    data object NetworkError : PublicProfileResult
    data object SessionExpired : PublicProfileResult
    data object ServerError : PublicProfileResult
}

interface ProfileRepository {
    /** `GET /profiles/me`. */
    suspend fun load(): ProfileLoadResult

    /** `PATCH /profiles/me`, both fields with [expectedRevision]. */
    suspend fun save(draft: ProfileDraft, expectedRevision: Int): ProfileSaveResult

    /** `GET /profiles/{profileId}`. */
    suspend fun profile(profileId: String): PublicProfileResult
}
