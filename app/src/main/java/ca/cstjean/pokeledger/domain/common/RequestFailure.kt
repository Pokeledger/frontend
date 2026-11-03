package ca.cstjean.pokeledger.domain.common

/** Why a request did not produce a usable answer (as opposed to an answer that refuses the input). */
enum class RequestFailure {
    NETWORK,
    SERVER,
    TOO_MANY_REQUESTS,

    /** The session is gone (401): the user has to sign in again. */
    SESSION_EXPIRED
}

/** One page of a paginated list (RM-CAT-13). */
data class PagedResult<T>(val items: List<T>, val page: Int, val total: Int) {
    val hasMore: Boolean get() = page * PAGE_SIZE < total

    companion object {
        /** Number of items asked per page. */
        const val PAGE_SIZE = 10
    }
}
