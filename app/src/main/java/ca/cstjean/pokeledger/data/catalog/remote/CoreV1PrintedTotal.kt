package ca.cstjean.pokeledger.data.catalog.remote

/** Core main maps set.total (including secret cards) to printedTotal. Never show it as printed text. */
internal fun CatalogCardDto.withoutUnreliablePrintedTotal(): CatalogCardDto =
    copy(printedTotal = null)

internal fun CatalogPageDto.withoutUnreliablePrintedTotal(): CatalogPageDto =
    copy(items = items.map { it.withoutUnreliablePrintedTotal() })
