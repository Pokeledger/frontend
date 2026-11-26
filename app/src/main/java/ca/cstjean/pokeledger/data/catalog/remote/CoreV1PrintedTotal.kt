package ca.cstjean.pokeledger.data.catalog.remote

/** The printed number of a card without the total that may follow it: `025/165` → `025`; blank → null. */
internal fun printedNumberOf(collectorNumber: String?): String? =
    collectorNumber?.substringBefore('/')?.trim()?.ifEmpty { null }
