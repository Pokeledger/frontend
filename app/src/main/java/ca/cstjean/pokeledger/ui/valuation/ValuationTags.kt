package ca.cstjean.pokeledger.ui.valuation

object ValuationTags {
    const val BACK = "valuation_back"
    const val REFRESH = "valuation_refresh"
    const val LIST = "valuation_list"
    const val LOADING = "valuation_loading"
    const val ERROR = "valuation_error"
    const val RETRY = "valuation_retry"
    const val EMPTY = "valuation_empty"
    const val TOTAL = "valuation_total"
    const val PRICED = "valuation_priced"
    const val UNPRICED = "valuation_unpriced"
    const val STALE = "valuation_stale"
    const val FILTER_NONE = "valuation_filter_none"

    fun filter(filter: ValuationFilter) = "valuation_filter_${filter.name.lowercase()}"

    fun sort(sort: ValuationSort) = "valuation_sort_${sort.name.lowercase()}"

    /** The line of a possession; a tap unfolds its [details]. */
    fun row(id: String) = "valuation_row_$id"

    fun details(id: String) = "valuation_details_$id"
}
