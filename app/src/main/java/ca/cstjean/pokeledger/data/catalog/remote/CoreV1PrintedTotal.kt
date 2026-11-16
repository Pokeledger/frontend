package ca.cstjean.pokeledger.data.catalog.remote

/** Core main maps set.total (including secret cards) to printedTotal. Never show it as printed text. */
internal fun CatalogCardDto.withoutUnreliablePrintedTotal(): CatalogCardDto =
    copy(printedTotal = null)

internal fun CatalogPageDto.withoutUnreliablePrintedTotal(): CatalogPageDto =
    copy(items = items.map { it.withoutUnreliablePrintedTotal() })

/** The number read on a card (`025/165`) as printed and without its leading zeros: `[025, 25]`. */
internal fun printedNumberForms(collectorNumber: String?): List<String> {
    val number = collectorNumber?.substringBefore('/')?.trim().orEmpty()
    if (number.isEmpty()) return emptyList()
    return listOf(number, number.trimStart('0').ifEmpty { "0" }).distinct()
}
