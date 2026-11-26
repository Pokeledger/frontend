package ca.cstjean.pokeledger.ui.trades

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.profile.PublicProfileResult
import ca.cstjean.pokeledger.domain.profile.SocialRepository
import ca.cstjean.pokeledger.domain.profile.SocialResult
import ca.cstjean.pokeledger.domain.trades.Direction
import ca.cstjean.pokeledger.domain.trades.FriendRequest
import ca.cstjean.pokeledger.domain.trades.TradeRefusal
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import ca.cstjean.pokeledger.domain.trades.TradeResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the last friend action did, shown once. */
enum class FriendOutcome { SENT, ACCEPTED, REJECTED, REMOVED }

data class FriendsUiState(
    val friends: TradeList<PublicProfile> = TradeList(),
    val incoming: TradeList<FriendRequest> = TradeList(),
    val outgoing: TradeList<FriendRequest> = TradeList(),
    val recipientId: String = "",
    val busy: Boolean = false,
    val problem: TradeProblem? = null,
    val outcome: FriendOutcome? = null,
    val confirmRemove: PublicProfile? = null
)

/**
 * Plus › Amis: friends, requests received (accept or refuse) and sent, and a request sent to a
 * profile id given by its owner. A friendship never gives the contact message. Everything is read again after a
 * change, since the rights depend on it.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // One function per action of the screen.
class FriendsViewModel @Inject constructor(
    private val trades: TradeRepository,
    private val social: SocialRepository? = null
) : ViewModel() {
    private val mutableState = MutableStateFlow(FriendsUiState())
    val state: StateFlow<FriendsUiState> = mutableState.asStateFlow()
    private var generation = 0L

    fun open() = viewModelScope.launch {
        if (!mutableState.value.busy) readAll()
    }

    private suspend fun readAll() {
        val request = ++generation
        mutableState.update {
            it.copy(
                friends = it.friends.loading(1),
                incoming = it.incoming.loading(1),
                outgoing = it.outgoing.loading(1)
            )
        }
        val friends = trades.friends(1)
        val incoming = trades.friendRequests(Direction.INCOMING, 1)
        val outgoing = trades.friendRequests(Direction.OUTGOING, 1)
        if (request != generation) return
        mutableState.update {
            it.copy(
                friends = it.friends.with(friends) { profile -> profile.id },
                incoming = it.incoming.with(incoming) { request -> request.id },
                outgoing = it.outgoing.with(outgoing) { request -> request.id }
            )
        }
    }

    fun moreFriends() = viewModelScope.launch {
        if (mutableState.value.busy) return@launch
        val list = mutableState.value.friends
        if (list.isLoading) return@launch
        val page = list.requestedPage ?: (list.page + 1)
        mutableState.update { it.copy(friends = it.friends.loading(page)) }
        val request = generation
        val result = trades.friends(page)
        if (request != generation) return@launch
        mutableState.update { it.copy(friends = it.friends.with(result) { profile -> profile.id }) }
    }

    fun moreRequests(direction: Direction) = viewModelScope.launch {
        val current = mutableState.value
        if (current.busy) return@launch
        val list = if (direction == Direction.INCOMING) current.incoming else current.outgoing
        if (list.isLoading) return@launch
        val page = list.requestedPage ?: (list.page + 1)
        mutableState.update {
            if (direction == Direction.INCOMING) {
                it.copy(incoming = it.incoming.loading(page))
            } else {
                it.copy(outgoing = it.outgoing.loading(page))
            }
        }
        val request = generation
        val result = trades.friendRequests(direction, page)
        if (request != generation) return@launch
        mutableState.update {
            if (direction == Direction.INCOMING) {
                it.copy(incoming = it.incoming.with(result) { request -> request.id })
            } else {
                it.copy(outgoing = it.outgoing.with(result) { request -> request.id })
            }
        }
    }

    fun changeRecipient(value: String) = mutableState.update {
        it.copy(recipientId = value, problem = null, outcome = null)
    }

    fun send() {
        val id = mutableState.value.recipientId.trim()
        if (id.isEmpty()) {
            mutableState.update { it.copy(problem = TradeProblem.Refused(TradeRefusal.INVALID)) }
            return
        }
        act(FriendOutcome.SENT, clearRecipient = true) {
            val lookup = social
            if (lookup == null) {
                trades.sendFriendRequest(id)
            } else {
                when (val found = lookup.search(id, 1)) {
                    is SocialResult.Success -> {
                        val person = found.value.items.firstOrNull {
                            it.profile.username.equals(id, true)
                        }
                        if (person == null) {
                            TradeResult.Refused(TradeRefusal.NOT_FOUND)
                        } else {
                            trades.sendFriendRequest(person.profile.id)
                        }
                    }

                    // A missing search route is the server's lack, not the user's typing.
                    is SocialResult.Failure -> TradeResult.Failed(
                        if (found.unavailable) RequestFailure.SERVER else found.failure
                    )
                }
            }
        }
    }

    fun accept(request: FriendRequest) = act(FriendOutcome.ACCEPTED) {
        trades.acceptFriendRequest(request.id)
    }

    fun reject(request: FriendRequest) = act(FriendOutcome.REJECTED) {
        trades.rejectFriendRequest(request.id)
    }

    fun askRemove(friend: PublicProfile?) = mutableState.update { it.copy(confirmRemove = friend) }

    fun remove(friend: PublicProfile) {
        mutableState.update { it.copy(confirmRemove = null) }
        act(FriendOutcome.REMOVED) { trades.removeFriend(friend.id) }
    }

    private fun act(
        outcome: FriendOutcome,
        clearRecipient: Boolean = false,
        call: suspend () -> TradeResult<*>
    ) {
        if (mutableState.value.busy) return
        viewModelScope.launch {
            generation++
            mutableState.update { it.copy(busy = true, problem = null, outcome = null) }
            val result = call()
            mutableState.update {
                it.copy(
                    busy = false,
                    problem = result.problem(),
                    outcome = outcome.takeIf { result is TradeResult.Success },
                    recipientId = if (clearRecipient &&
                        result is TradeResult.Success
                    ) {
                        ""
                    } else {
                        it.recipientId
                    }
                )
            }
            readAll()
        }
    }
}

data class PublicProfileUiState(
    val profile: PublicProfile? = null,
    val isLoading: Boolean = false,
    val missing: Boolean = false,
    val loadProblem: TradeProblem? = null,
    val busy: Boolean = false,
    val requestSent: Boolean = false,
    /** `none`, `friend`, `incoming`, `outgoing`; null while it could not be checked. */
    val relationship: String? = "none",
    /** The link is being read: no friend action is offered meanwhile. */
    val checkingRelationship: Boolean = false,
    val problem: TradeProblem? = null
)

/**
 * Someone else's profile: only what `PublicProfile` gives, never a contact. A 404 shows nothing of it
 * (unknown, or private and not a friend). « Ajouter en ami » sends a request.
 */
@HiltViewModel
class PublicProfileViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    private val trades: TradeRepository,
    private val social: SocialRepository? = null
) : ViewModel() {
    private val mutableState = MutableStateFlow(PublicProfileUiState())
    val state: StateFlow<PublicProfileUiState> = mutableState.asStateFlow()

    fun open(profileId: String) = viewModelScope.launch {
        mutableState.value = PublicProfileUiState(isLoading = true)
        mutableState.value = when (val result = profiles.profile(profileId)) {
            // With a search to read the link, it starts unknown: no « Ajouter en ami » before it is known.
            is PublicProfileResult.Success -> PublicProfileUiState(
                profile = result.profile,
                relationship = if (social == null) "none" else null,
                checkingRelationship = social != null
            )

            PublicProfileResult.NotFound -> PublicProfileUiState(missing = true)

            PublicProfileResult.NetworkError -> failed(RequestFailure.NETWORK)

            PublicProfileResult.SessionExpired ->
                failed(RequestFailure.SESSION_EXPIRED)

            PublicProfileResult.ServerError -> failed(RequestFailure.SERVER)
        }
        checkRelationship()
    }

    /**
     * Reads the link with this person (the search gives it). When it cannot be read, it stays unknown rather
     * than « none »: offering « Ajouter en ami » to a friend would only end in a refusal.
     */
    fun checkRelationship() = viewModelScope.launch {
        val profile = mutableState.value.profile ?: return@launch
        val lookup = social ?: return@launch
        mutableState.update { it.copy(relationship = null, checkingRelationship = true) }
        val relation = when (val result = lookup.search(profile.username, 1)) {
            is SocialResult.Success -> result.value.items.firstOrNull {
                it.profile.id == profile.id
            }?.relationship ?: "none"

            is SocialResult.Failure -> null
        }
        mutableState.update { it.copy(relationship = relation, checkingRelationship = false) }
    }

    private fun failed(failure: RequestFailure) =
        PublicProfileUiState(loadProblem = TradeProblem.Failed(failure))

    fun addFriend() {
        val profile = mutableState.value.profile ?: return
        if (mutableState.value.busy) return
        viewModelScope.launch {
            mutableState.update { it.copy(busy = true, problem = null) }
            val result = trades.sendFriendRequest(profile.id)
            mutableState.update {
                it.copy(
                    busy = false,
                    requestSent = result is TradeResult.Success,
                    problem = result.problem()
                )
            }
        }
    }
}

data class AddFriendUiState(
    val sentTo: Set<String> = emptySet(),
    val busyFor: String? = null,
    val problem: TradeProblem? = null,
    /** Whether links are read before offering the button; without, every person is offered it. */
    val readsLinks: Boolean = false,
    /** `none`, `friend`, `incoming`, `outgoing` by profile id; null when it could not be read. */
    val relationships: Map<String, String?> = emptyMap()
)

/**
 * « Ajouter en ami » next to the owner of an offer or the other participant of a proposal: the request is
 * sent to that profile id, even when the profile itself is private (its id was shown by the trade). The link
 * with that person is read first ([check], like on a public profile): a friend, or someone with a request
 * on the way, is shown as such instead of the button.
 */
@HiltViewModel
class AddFriendViewModel @Inject constructor(
    private val trades: TradeRepository,
    private val social: SocialRepository? = null
) : ViewModel() {
    private val mutableState = MutableStateFlow(AddFriendUiState(readsLinks = social != null))
    val state: StateFlow<AddFriendUiState> = mutableState.asStateFlow()
    private val checking = mutableSetOf<String>()

    /** Reads the link with [profile] once (the search by pseudo gives it); it stays unknown when it cannot. */
    fun check(profile: PublicProfile) {
        val lookup = social ?: return
        if (profile.id in mutableState.value.relationships || !checking.add(profile.id)) return
        viewModelScope.launch {
            val relation = when (val result = lookup.search(profile.username, 1)) {
                is SocialResult.Success -> result.value.items.firstOrNull {
                    it.profile.id == profile.id
                }?.relationship ?: "none"

                is SocialResult.Failure -> null
            }
            checking.remove(profile.id)
            mutableState.update {
                it.copy(
                    relationships =
                        it.relationships + (profile.id to relation)
                )
            }
        }
    }

    fun send(profileId: String) {
        if (mutableState.value.busyFor != null) return
        viewModelScope.launch {
            mutableState.update { it.copy(busyFor = profileId, problem = null) }
            val result = trades.sendFriendRequest(profileId)
            mutableState.update {
                it.copy(
                    busyFor = null,
                    sentTo = if (result is TradeResult.Success) {
                        it.sentTo + profileId
                    } else {
                        it.sentTo
                    },
                    problem = result.problem()
                )
            }
        }
    }
}
