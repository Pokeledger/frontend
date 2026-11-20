package ca.cstjean.pokeledger.ui.trades

import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.trades.TradePage
import ca.cstjean.pokeledger.domain.trades.TradeRefusal
import ca.cstjean.pokeledger.domain.trades.TradeResult

/** What went wrong with a social request: a refusal the user can understand, or a request failure. */
sealed interface TradeProblem {
    data class Refused(val refusal: TradeRefusal) : TradeProblem
    data class Failed(val failure: RequestFailure) : TradeProblem
}

fun TradeResult<*>.problem(): TradeProblem? = when (this) {
    is TradeResult.Success -> null
    is TradeResult.Refused -> TradeProblem.Refused(refusal)
    is TradeResult.Failed -> TradeProblem.Failed(failure)
}

internal fun ProfileLoadResult.problem(): TradeProblem? = when (this) {
    is ProfileLoadResult.Success -> null
    ProfileLoadResult.NetworkError -> TradeProblem.Failed(RequestFailure.NETWORK)
    ProfileLoadResult.SessionExpired -> TradeProblem.Failed(RequestFailure.SESSION_EXPIRED)
    ProfileLoadResult.ServerError -> TradeProblem.Failed(RequestFailure.SERVER)
}

/**
 * A paginated list on screen: the items read so far stay shown while the next page loads or after it fails
 * ([problem] then concerns the next page only).
 */
data class TradeList<T>(
    val items: List<T> = emptyList(),
    val page: Int = 0,
    val total: Int = 0,
    val pageSize: Int = 0,
    val isLoading: Boolean = false,
    val problem: TradeProblem? = null,
    val requestedPage: Int? = null
) {
    val isLoaded: Boolean get() = page > 0
    val hasMore: Boolean get() = isLoaded && page.toLong() * pageSize < total

    fun loading(requestedPage: Int = page + 1) =
        copy(isLoading = true, problem = null, requestedPage = requestedPage)

    /** Page 1 replaces the list (criteria changed, refresh); a later page is appended without repeating an id. */
    fun with(result: TradeResult<TradePage<T>>, idOf: (T) -> String): TradeList<T> = when (result) {
        is TradeResult.Success -> {
            val next = result.value
            val merged = if (next.page == 1) {
                next.items
            } else {
                val known = items.map(idOf).toSet()
                items + next.items.filterNot { idOf(it) in known }
            }
            TradeList(merged, next.page, next.total, next.pageSize)
        }

        else -> copy(isLoading = false, problem = result.problem())
    }
}
