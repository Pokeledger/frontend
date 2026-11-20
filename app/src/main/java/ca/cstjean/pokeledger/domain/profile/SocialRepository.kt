package ca.cstjean.pokeledger.domain.profile

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload

data class Person(val profile: PublicProfile, val canView: Boolean, val relationship: String)
data class SharedBinderSummary(val id: String, val name: String, val cardCount: Int)
data class SharedEntry(
    val id: String,
    val card: CatalogCard,
    val finish: String,
    val photoUrl: String?
)
data class SocialPage<T>(val items: List<T>, val page: Int, val total: Int)

sealed interface SocialResult<out T> {
    data class Success<T>(val value: T) : SocialResult<T>

    /** [unavailable]: 404, the profile, binder or route is not there; [failure] says why otherwise. */
    data class Failure(
        val unavailable: Boolean = false,
        val failure: RequestFailure = RequestFailure.SERVER
    ) : SocialResult<Nothing>
}

interface SocialRepository {
    suspend fun search(username: String, page: Int): SocialResult<SocialPage<Person>>
    suspend fun binders(profileId: String, page: Int): SocialResult<SocialPage<SharedBinderSummary>>
    suspend fun binder(
        profileId: String,
        binderId: String,
        page: Int
    ): SocialResult<SocialPage<SharedEntry>>
    suspend fun avatar(photo: PhotoUpload?, revision: Int): SocialResult<OwnProfile>
}
