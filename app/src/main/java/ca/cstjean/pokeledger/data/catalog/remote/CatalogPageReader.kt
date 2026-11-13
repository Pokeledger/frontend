package ca.cstjean.pokeledger.data.catalog.remote

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerializationException

/** Complete ordered catalogue reads, with at most four HTTP requests in flight. No partial result escapes. */
internal suspend fun readCatalogPages(
    isCurrent: () -> Boolean,
    load: suspend (Int) -> CatalogPageDto
): List<CatalogCardDto> = coroutineScope {
    suspend fun read(page: Int): CatalogPageDto {
        if (!isCurrent()) throw CancellationException("Session changed")
        val result = load(page)
        if (!isCurrent()) throw CancellationException("Session changed")
        return result
    }
    val first = read(1)
    val total = first.total
    if (total < first.items.size || total < 0) throw SerializationException("Invalid catalog total")
    if (total == 0) return@coroutineScope emptyList()
    val batchSize = first.items.size
    if (batchSize == 0) throw SerializationException("Incomplete catalog page")
    val pageCount = (total - 1) / batchSize + 1
    val batches = mutableListOf(first.items)
    for (window in (2..pageCount).chunked(CatalogReads.CONCURRENT)) {
        val pages = window.map { page ->
            async {
                val result = read(page)
                val expected = minOf(batchSize, total - (page - 1) * batchSize)
                if (result.total != total || result.page != page || result.items.size != expected) {
                    throw SerializationException("Catalog changed or incomplete page")
                }
                result.items
            }
        }.awaitAll()
        batches.addAll(pages)
    }
    val cards = batches.flatten()
    if (cards.size != total || cards.map { it.id }.toSet().size != total) {
        throw SerializationException("Incomplete or duplicate catalog")
    }
    cards
}

private object CatalogReads {
    const val CONCURRENT = 4
}
