package ca.cstjean.pokeledger.domain.history

/** What the history can be narrowed to. [apiValue] is the `type` of docs/api/history.md. */
enum class HistoryType(val apiValue: String) {
    ACQUISITION("acquisition"),
    REMOVAL("removal"),
    CORRECTION("correction"),
    IMPORT("import");

    companion object {
        fun fromApi(value: String): HistoryType? = entries.firstOrNull { it.apiValue == value }
    }
}

/** The order of the history by date. [apiValue] is the `order` of docs/api/history.md. */
enum class HistoryOrder(val apiValue: String) {
    NEWEST_FIRST("desc"),
    OLDEST_FIRST("asc");

    companion object {
        fun fromApi(value: String): HistoryOrder? = entries.firstOrNull { it.apiValue == value }
    }
}

/** The filter and the order chosen on the history. The default shows everything, newest first. */
data class HistoryQuery(
    val type: HistoryType? = null,
    val order: HistoryOrder = HistoryOrder.NEWEST_FIRST
)
