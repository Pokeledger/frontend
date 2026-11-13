package ca.cstjean.pokeledger.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.history.HistoryOrder
import ca.cstjean.pokeledger.domain.history.HistoryQuery
import ca.cstjean.pokeledger.domain.history.HistoryRepository
import ca.cstjean.pokeledger.domain.history.HistoryResult
import ca.cstjean.pokeledger.domain.history.HistoryType
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The history of the signed-in account, newest first unless reversed or narrowed to one type, read page by
 * page (RM-HIS-05). The server orders the events and gives the cursor of the next page; the app only
 * appends, so a page never repeats a line already shown (a repeated identifier is dropped as a
 * safeguard). Reading again starts from the first events of the query and replaces the list.
 * Nothing here changes the collection: there is no restoration (RM-HIS-06).
 */
@HiltViewModel
class HistoryViewModel @Inject constructor(private val repository: HistoryRepository) :
    ViewModel() {

    private val mutableState = MutableStateFlow(HistoryUiState())
    val state: StateFlow<HistoryUiState> = mutableState.asStateFlow()

    // One reading at a time: a new first page cancels a page that was being added.
    private var job: Job? = null

    /** Called each time the screen is shown: the newest events are read, the ones on screen staying until then. */
    fun refresh() = readFirstPage(pulled = false)

    /** « Pull to refresh »; a pull while one runs is ignored. */
    fun pullToRefresh() {
        if (mutableState.value.isRefreshing) return
        readFirstPage(pulled = true)
    }

    /** Shows only the events of [type], or all of them when it is null; the list is read again from its start. */
    fun filterBy(type: HistoryType?) = change { it.copy(type = type) }

    /** Orders the events by date, newest or oldest first; the list is read again from its start. */
    fun sortBy(order: HistoryOrder) = change { it.copy(order = order) }

    // Keep the previous events visible until the new first page answers; its cursor is discarded.
    private fun change(update: (HistoryQuery) -> HistoryQuery) {
        val query = update(mutableState.value.query)
        if (query == mutableState.value.query) return
        mutableState.update {
            it.copy(
                query = query,
                nextCursor = null,
                isLoading = it.events.isEmpty(),
                isRefreshing = it.events.isNotEmpty()
            )
        }
        readFirstPage(pulled = false)
    }

    private fun readFirstPage(pulled: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            mutableState.update {
                it.copy(
                    isLoading = it.events.isEmpty() && !pulled,
                    isRefreshing = pulled || it.events.isNotEmpty(),
                    isLoadingMore = false,
                    failure = null,
                    moreFailure = null
                )
            }
            when (val result = repository.events(cursor = null, query = mutableState.value.query)) {
                is HistoryResult.Success -> mutableState.update {
                    it.copy(
                        events = result.page.events.distinctBy { event -> event.id },
                        nextCursor = result.page.nextCursor,
                        isLoading = false,
                        isRefreshing = false
                    )
                }

                is HistoryResult.Failed -> mutableState.update {
                    it.copy(isLoading = false, isRefreshing = false, failure = result.failure)
                }
            }
        }
    }

    /** Reads the page after the last one shown. Ignored while a reading runs or on the last page. */
    fun loadMore() {
        val current = mutableState.value
        val cursor = current.nextCursor ?: return
        if (current.isLoading || current.isRefreshing || current.isLoadingMore) return
        job = viewModelScope.launch {
            mutableState.update { it.copy(isLoadingMore = true, moreFailure = null) }
            when (val result = repository.events(cursor, current.query)) {
                is HistoryResult.Success -> mutableState.update {
                    val shown = it.events.mapTo(HashSet()) { event -> event.id }
                    it.copy(
                        events =
                            it.events + result.page.events.filter { event -> event.id !in shown },
                        nextCursor = result.page.nextCursor,
                        isLoadingMore = false
                    )
                }

                is HistoryResult.Failed -> mutableState.update {
                    it.copy(isLoadingMore = false, moreFailure = result.failure)
                }
            }
        }
    }
}
