package ca.cstjean.pokeledger.data.profile.remote

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/** Proposed Core additions; simulated with the profile switch until delivered. */
interface SocialApi {
    @GET("profiles")
    suspend fun search(
        @Query("username") username: String,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Response<PeoplePageDto>

    @GET("profiles/{profileId}/binders")
    suspend fun binders(
        @Path("profileId") profileId: String,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Response<SharedBindersDto>

    @GET("profiles/{profileId}/binders/{binderId}")
    suspend fun binder(
        @Path("profileId") profileId: String,
        @Path("binderId") binderId: String,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Response<SharedBinderDto>

    @Multipart
    @PUT("profiles/me/avatar")
    suspend fun avatar(
        @Part photo: MultipartBody.Part,
        @Part("expectedRevision") revision: RequestBody
    ): Response<OwnProfileDto>

    @DELETE("profiles/me/avatar")
    suspend fun removeAvatar(@Query("expectedRevision") revision: Int): Response<OwnProfileDto>
}

@Serializable
data class PersonDto(val profile: PublicProfileDto, val canView: Boolean, val relationship: String)

@Serializable
data class PeoplePageDto(
    val items: List<PersonDto>,
    val page: Int,
    val pageSize: Int,
    val total: Int
)

@Serializable
data class SharedBinderSummaryDto(
    val id: String,
    val name: String,
    val cardCount: Int,
    val color: String?
)

@Serializable
data class SharedBindersDto(
    val items: List<SharedBinderSummaryDto>,
    val page: Int,
    val pageSize: Int,
    val total: Int
)

/** Intentionally excludes possession ids, stock, duplicates and contact. */
@Serializable
data class SharedEntryDto(
    val id: String,
    val position: Int,
    val card: CatalogCardDto,
    val finish: String,
    val photoUrl: String?
)

@Serializable
data class SharedBinderDto(
    val id: String,
    val name: String,
    val items: List<SharedEntryDto>,
    val page: Int,
    val pageSize: Int,
    val total: Int
)
