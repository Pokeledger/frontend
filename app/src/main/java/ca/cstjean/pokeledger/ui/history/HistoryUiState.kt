package ca.cstjean.pokeledger.ui.history

import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.history.HistoryEvent
import ca.cstjean.pokeledger.domain.history.HistoryQuery

/**
 * State of the history. Four distinct situations: loading ([isLoading]), error ([failure] with no
 * [events]), empty ([events] empty with neither of the others) and the list. A failure of a later page
 * ([moreFailure]) or of a pull ([failure] with events) keeps the events on screen.
 */
data class HistoryUiState(
    val events: List<HistoryEvent> = emptyList(),
    /** Where the next page starts; null on the last page. Opaque: only the server reads it. */
    val nextCursor: String? = null,
    val isLoading: Boolean = true,
    /** The list is read again by a pull, the events staying on screen. */
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val failure: RequestFailure? = null,
    val moreFailure: RequestFailure? = null,
    /** The type shown and the order of the dates; the default is everything, newest first. */
    val query: HistoryQuery = HistoryQuery()
) {
    val isEmpty: Boolean get() = events.isEmpty() && !isLoading && failure == null
    val hasMore: Boolean get() = nextCursor != null
}
