package ca.cstjean.pokeledger.ui.trades

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.profile.Person
import ca.cstjean.pokeledger.domain.profile.SharedBinderSummary
import ca.cstjean.pokeledger.domain.profile.SharedEntry
import ca.cstjean.pokeledger.domain.profile.SocialRepository
import ca.cstjean.pokeledger.domain.profile.SocialResult
import ca.cstjean.pokeledger.domain.trades.TradeRepository
import ca.cstjean.pokeledger.domain.trades.TradeResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PeopleState(
    val query: String = "",
    val people: List<Person> = emptyList(),
    val page: Int = 0,
    val total: Int = 0,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val sending: Boolean = false,
    /** Why the last friend request failed; distinct from [failed], which concerns the search. */
    val sendProblem: TradeProblem? = null
)

@HiltViewModel
class PeopleViewModel @Inject constructor(
    private val social: SocialRepository,
    private val trades: TradeRepository
) : ViewModel() {
    private val mutable = MutableStateFlow(PeopleState())
    val state = mutable.asStateFlow()
    private var searchJob: Job? = null

    fun query(value: String) {
        searchJob?.cancel()
        mutable.value = PeopleState(query = value)
        if (value.isBlank()) return
        searchJob = viewModelScope.launch {
            delay(SEARCH_DELAY_MILLIS)
            read(1)
        }
    }

    fun more() {
        if (mutable.value.loading || mutable.value.query.isBlank()) return
        searchJob = viewModelScope.launch { read(mutable.value.page + 1) }
    }

    private suspend fun read(page: Int) {
        mutable.update { it.copy(loading = true, failed = false) }
        when (val result = social.search(mutable.value.query.trim(), page)) {
            is SocialResult.Success -> mutable.update {
                it.copy(
                    people = (
                        (
                            if (page ==
                                1
                            ) {
                                emptyList()
                            } else {
                                it.people
                            }
                            ) + result.value.items
                        ).distinctBy { person -> person.profile.id },
                    page = result.value.page,
                    total = result.value.total,
                    loading = false
                )
            }

            is SocialResult.Failure -> mutable.update { it.copy(loading = false, failed = true) }
        }
    }

    fun send(person: Person) {
        if (mutable.value.sending) return
        viewModelScope.launch {
            mutable.update { it.copy(sending = true, sendProblem = null) }
            val result = trades.sendFriendRequest(person.profile.id)
            mutable.update { state ->
                state.copy(
                    sending = false,
                    sendProblem = result.problem(),
                    people = state.people.map {
                        if (it.profile.id == person.profile.id &&
                            result is TradeResult.Success
                        ) {
                            it.copy(relationship = "outgoing")
                        } else {
                            it
                        }
                    }
                )
            }
        }
    }
}

data class SharedBindersState(
    val binders: List<SharedBinderSummary> = emptyList(),
    val selected: SharedBinderSummary? = null,
    val entries: List<SharedEntry> = emptyList(),
    val page: Int = 0,
    val total: Int = 0,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val unavailable: Boolean = false
)

@HiltViewModel
class SharedBindersViewModel @Inject constructor(private val social: SocialRepository) :
    ViewModel() {
    private val mutable = MutableStateFlow(SharedBindersState())
    val state = mutable.asStateFlow()
    private var owner = ""
    private var job: Job? = null

    /** Reopening the same profile (rotation, return to the screen) keeps the binder and pages already read. */
    fun open(profileId: String) {
        if (profileId == owner) return
        owner = profileId
        select(null)
    }
    fun select(binder: SharedBinderSummary?) {
        job?.cancel()
        mutable.value = SharedBindersState(selected = binder)
        more()
    }
    fun more() {
        if (mutable.value.loading) return
        job = viewModelScope.launch {
            val current = mutable.value
            mutable.update { it.copy(loading = true, failed = false) }
            val selected = current.selected
            if (selected == null) {
                when (val result = social.binders(owner, current.page + 1)) {
                    is SocialResult.Success -> mutable.update {
                        it.copy(
                            binders = (
                                it.binders +
                                    result.value.items
                                ).distinctBy { binder -> binder.id },
                            page = result.value.page,
                            total = result.value.total,
                            loading = false
                        )
                    }

                    is SocialResult.Failure -> fail(result)
                }
            } else {
                when (val result = social.binder(owner, selected.id, current.page + 1)) {
                    is SocialResult.Success -> mutable.update {
                        it.copy(
                            entries = (
                                it.entries +
                                    result.value.items
                                ).distinctBy { entry -> entry.id },
                            page = result.value.page,
                            total = result.value.total,
                            loading = false
                        )
                    }

                    is SocialResult.Failure -> fail(result)
                }
            }
        }
    }
    private fun fail(result: SocialResult.Failure) {
        mutable.update {
            if (result.unavailable) {
                SharedBindersState(
                    unavailable = true
                )
            } else {
                it.copy(loading = false, failed = true)
            }
        }
    }
}

private const val SEARCH_DELAY_MILLIS = 300L
