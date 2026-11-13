package ca.cstjean.pokeledger.domain.profile

data class Profile(
    val email: String?,
    val username: String,
    val displayName: String?,
    val bio: String?
)

data class ProfileDraft(val displayName: String, val bio: String)

enum class ProfileField { DISPLAY_NAME, BIO }

enum class ProfileFieldError { TOO_LONG }

sealed interface ProfileLoadResult {
    data class Success(val profile: Profile) : ProfileLoadResult
    data object NetworkError : ProfileLoadResult
    data object SessionExpired : ProfileLoadResult
    data object ServerError : ProfileLoadResult
}

sealed interface ProfileSaveResult {
    data class Success(val profile: Profile) : ProfileSaveResult
    data object Rejected : ProfileSaveResult
    data object NetworkError : ProfileSaveResult
    data object SessionExpired : ProfileSaveResult
    data object ServerError : ProfileSaveResult
}

interface ProfileRepository {
    suspend fun load(): ProfileLoadResult

    suspend fun save(draft: ProfileDraft): ProfileSaveResult
}
