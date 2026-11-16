package ca.cstjean.pokeledger.data.profile.mock

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockSocialSeed
import ca.cstjean.pokeledger.data.common.mock.MockState
import ca.cstjean.pokeledger.data.common.mock.StoredProfile
import ca.cstjean.pokeledger.data.common.mock.socialIdentity
import ca.cstjean.pokeledger.data.inventory.mock.MockPhotoFiles
import ca.cstjean.pokeledger.data.inventory.mock.MockPhotos
import ca.cstjean.pokeledger.data.profile.remote.OwnProfileDto
import ca.cstjean.pokeledger.data.profile.remote.PeoplePageDto
import ca.cstjean.pokeledger.data.profile.remote.PersonDto
import ca.cstjean.pokeledger.data.profile.remote.PublicProfileDto
import ca.cstjean.pokeledger.data.profile.remote.SharedBinderDto
import ca.cstjean.pokeledger.data.profile.remote.SharedBinderSummaryDto
import ca.cstjean.pokeledger.data.profile.remote.SharedBindersDto
import ca.cstjean.pokeledger.data.profile.remote.SharedEntryDto
import ca.cstjean.pokeledger.data.profile.remote.SocialApi
import ca.cstjean.pokeledger.domain.inventory.PhotoRules
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okio.Buffer
import retrofit2.Response

@Suppress("TooManyFunctions") // One method per route, with shared projections and authorization.
class MockSocialApi @Inject constructor(
    json: Json,
    private val server: MockServer,
    private val files: MockPhotoFiles
) : SocialApi {
    private val responses = MockResponses(json)

    override suspend fun search(
        username: String,
        page: Int,
        pageSize: Int
    ): Response<PeoplePageDto> = answer { state, me ->
        state.accounts.forEach { state.social.profileOf(it.id, it.username) }
        val all = state.social.profiles.filter {
            it.id != me.id && username.isNotBlank() &&
                it.username.contains(username.trim(), true)
        }.sortedWith(
            compareBy({
                !it.username.equals(username.trim(), true)
            }, { it.username.lowercase() }, { it.id })
        )
        Response.success(
            PeoplePageDto(
                slice(all, page, pageSize).map {
                    PersonDto(
                        it.publicDto(),
                        state.social.canSee(me.id, it.id),
                        relationship(state, me.id, it.id)
                    )
                },
                page,
                pageSize,
                all.size
            )
        )
    }

    override suspend fun binders(
        profileId: String,
        page: Int,
        pageSize: Int
    ): Response<SharedBindersDto> = answer { state, me ->
        if (!state.social.canSee(me.id, profileId)) return@answer missing("PROFILE_NOT_FOUND")
        val data = state.users[profileId] ?: state.users["remote:$profileId"]
        val all = data?.binders.orEmpty().sortedWith(
            compareBy({
                it.name.lowercase()
            }, { it.id })
        )
        Response.success(
            SharedBindersDto(
                slice(all, page, pageSize).map { binder ->
                    SharedBinderSummaryDto(
                        binder.id,
                        binder.name,
                        binder.entries.count { entry ->
                            data?.possessions?.any {
                                it.id ==
                                    entry.possessionId
                            } ==
                                true
                        },
                        binder.color
                    )
                },
                page,
                pageSize,
                all.size
            )
        )
    }

    override suspend fun binder(
        profileId: String,
        binderId: String,
        page: Int,
        pageSize: Int
    ): Response<SharedBinderDto> = answer { state, me ->
        if (!state.social.canSee(me.id, profileId)) return@answer missing("PROFILE_NOT_FOUND")
        val data = state.users[profileId] ?: state.users["remote:$profileId"]
            ?: return@answer missing("BINDER_NOT_FOUND")
        val binder = data.binders.firstOrNull { it.id == binderId }
            ?: return@answer missing("BINDER_NOT_FOUND")
        val all = binder.entries.mapIndexedNotNull { index, entry ->
            val possession = data.possessions.firstOrNull { it.id == entry.possessionId }
                ?: return@mapIndexedNotNull null
            val card = MockCatalogData.find(possession.cardId)
                ?: data.localCards.firstOrNull { it.id == possession.cardId }
                ?: return@mapIndexedNotNull null
            SharedEntryDto(
                entry.id,
                index + 1,
                card,
                possession.finish,
                possession.photo?.let(MockPhotos::urlOf)
            )
        }
        Response.success(
            SharedBinderDto(
                binder.id,
                binder.name,
                slice(all, page, pageSize),
                page,
                pageSize,
                all.size
            )
        )
    }

    override suspend fun avatar(
        photo: MultipartBody.Part,
        revision: RequestBody
    ): Response<OwnProfileDto> = withContext(Dispatchers.IO) {
        val buffer = Buffer()
        photo.body.writeTo(buffer)
        val bytes = buffer.readByteArray()
        val mime = photo.body.contentType()?.toString()
        answer { state, me ->
            if (revision.number() !=
                me.revision
            ) {
                return@answer responses.error(MockResponses.HTTP_CONFLICT, "REVISION_CONFLICT")
            }
            if (PhotoRules.check(bytes.size.toLong(), mime) !=
                null
            ) {
                return@answer responses.invalid("photo", "INVALID_IMAGE")
            }
            val name = "avatar-${UUID.randomUUID()}.${MockPhotos.extensionOf(
                checkNotNull(mime)
            )}"
            files.save(name, bytes)
            val updated = me.copy(
                avatarUrl = MockPhotos.urlOf(name),
                revision = me.revision + 1
            )
            state.social.replace(updated)
            Response.success(updated.ownDto())
        }
    }

    override suspend fun removeAvatar(revision: Int): Response<OwnProfileDto> = answer {
            state,
            me
        ->
        if (revision !=
            me.revision
        ) {
            return@answer responses.error(MockResponses.HTTP_CONFLICT, "REVISION_CONFLICT")
        }
        val updated = me.copy(avatarUrl = null, revision = me.revision + 1)
        state.social.replace(updated)
        Response.success(updated.ownDto())
    }

    private suspend fun <T> answer(block: (MockState, StoredProfile) -> Response<T>): Response<T> {
        val identity = server.currentIdentity()
        return server.transaction { state ->
            val (id, username) = state.socialIdentity(identity)
                ?: return@transaction responses.error(
                    MockResponses.HTTP_UNAUTHORIZED,
                    "UNAUTHORIZED"
                )
            MockSocialSeed.addSharedBinders(state)
            block(state, state.social.profileOf(id, username))
        }
    }

    private fun relationship(state: MockState, me: String, other: String): String = when {
        state.social.areFriends(me, other) -> "friend"

        state.social.friendRequests.any {
            it.status == "pending" && it.senderId == me &&
                it.recipientId == other
        } -> "outgoing"

        state.social.friendRequests.any {
            it.status == "pending" && it.senderId == other &&
                it.recipientId == me
        } -> "incoming"

        else -> "none"
    }

    private fun <T> missing(code: String): Response<T> =
        responses.error(MockResponses.HTTP_NOT_FOUND, code)
    private fun <T> slice(all: List<T>, page: Int, size: Int): List<T> = all.drop(
        (page.coerceAtLeast(1) - 1) * size.coerceIn(1, MAX_PAGE_SIZE)
    ).take(size.coerceIn(1, MAX_PAGE_SIZE))
    private fun RequestBody.number(): Int? = Buffer().also { writeTo(it) }.readUtf8().toIntOrNull()
    private fun StoredProfile.publicDto() =
        PublicProfileDto(id, username, visibility, displayName, avatarUrl)
    private fun StoredProfile.ownDto() =
        OwnProfileDto(id, username, visibility, contactMessage, revision, displayName, avatarUrl)
    private companion object {
        const val MAX_PAGE_SIZE = 100
    }
}
