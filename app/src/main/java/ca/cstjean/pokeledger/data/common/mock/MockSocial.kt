package ca.cstjean.pokeledger.data.common.mock

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import kotlinx.serialization.Serializable

// Simulated data of the profiles, friends and trades (docs/api/trades-contract.md). They are shared by
// every account of the simulated server, unlike MockUserData which belongs to one account.

/** A profile; [id] is the account id (simulated Auth) or the real Auth user id. */
@Serializable
data class StoredProfile(
    val id: String,
    val username: String,
    val visibility: String = "private",
    val contactMessage: String? = null,
    val revision: Int = 0,
    val displayName: String = username,
    val avatarUrl: String? = null,
    // Display preferences of the account (`/profiles/me/preferences`), with Core's defaults.
    val theme: String = "eevee",
    val darkMode: String = "system",
    val language: String = "system"
)

@Serializable
data class StoredFriendRequest(
    val id: String,
    val senderId: String,
    val recipientId: String,
    val status: String = "pending",
    val createdAtMillis: Long
)

/**
 * A trade offer. The card is a copy of the catalog card at publication: the offer never exposes the possession
 * of its owner. [possessionId] stays on the server to check the stock again.
 */
@Serializable
data class StoredOffer(
    val id: String,
    val ownerId: String,
    val possessionId: String,
    val card: CatalogCardDto,
    val finish: String,
    val quantity: Int,
    val status: String = "active",
    val revision: Int = 0,
    val createdAtMillis: Long
)

@Serializable
data class StoredProposal(
    val id: String,
    val offerId: String,
    val requesterId: String,
    val ownerId: String,
    val quantity: Int,
    val status: String = "pending",
    val revision: Int = 0,
    val createdAtMillis: Long,
    val offeredItems: List<StoredProposalItem> = emptyList(),
    val requesterUserKey: String? = null
)

@Serializable
data class StoredProposalItem(
    val itemId: String,
    val card: CatalogCardDto,
    val finish: String,
    val quantity: Int
)

/** Everything the simulated social routes share. */
@Serializable
data class MockSocialState(
    val profiles: MutableList<StoredProfile> = mutableListOf(),
    val friendRequests: MutableList<StoredFriendRequest> = mutableListOf(),
    val offers: MutableList<StoredOffer> = mutableListOf(),
    val proposals: MutableList<StoredProposal> = mutableListOf(),
    var nextId: Int = 1,
    var sharedBindersSeeded: Boolean = false
) {
    fun profile(id: String): StoredProfile? = profiles.firstOrNull { it.id == id }

    /** The profile of an account, created private on its first use (nothing asked at sign-up). */
    fun profileOf(id: String, username: String): StoredProfile = profile(id)
        ?: StoredProfile(id = id, username = username).also { profiles += it }

    fun replace(profile: StoredProfile) {
        profiles.replaceAll { if (it.id == profile.id) profile else it }
    }

    fun areFriends(first: String, second: String): Boolean = friendRequests.any {
        it.status == "accepted" &&
            (
                (it.senderId == first && it.recipientId == second) ||
                    (it.senderId == second && it.recipientId == first)
                )
    }

    /**
     * Whether [viewerId] may see the profile [ownerId] and its offers: public, or private and a friend (choice
     * of the PO), or its own.
     */
    fun canSee(viewerId: String, ownerId: String): Boolean {
        val owner = profile(ownerId) ?: return false
        return ownerId == viewerId || owner.visibility == "public" || areFriends(viewerId, ownerId)
    }
}

/** The account behind a simulated request, as its profile id and username; null without a session. */
internal fun MockState.socialIdentity(identity: MockIdentity?): Pair<String, String>? =
    when (identity) {
        is MockIdentity.Simulated -> sessions[identity.token]
            ?.let { id -> accounts.firstOrNull { it.id == id } }
            ?.let { it.id to it.username }

        is MockIdentity.Remote -> identity.userId to identity.username.orEmpty()

        null -> null
    }

/** The key of the account's own data in [MockState.users] (see [MockServer.asUser]). */
internal fun MockState.userKey(identity: MockIdentity?): String? = when (identity) {
    is MockIdentity.Simulated -> sessions[identity.token]
    is MockIdentity.Remote -> "remote:${identity.userId}"
    null -> null
}

/** A new identifier of the social data; the counter is kept with them. */
internal fun MockState.nextSocialId(prefix: String): String = "$prefix-${social.nextId++}"
