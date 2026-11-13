package ca.cstjean.pokeledger.data.common

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import retrofit2.Response

/** Keep HTTP failures intact when an Android view needs several v0.1.0 requests. */
internal suspend fun <T> coreV1Response(block: suspend () -> T): Response<T> = try {
    Response.success(block())
} catch (failure: HttpException) {
    Response.error(failure.code(), requireNotNull(failure.response()?.errorBody()))
}

internal fun <T> Response<T>.requiredBody(): T {
    if (!isSuccessful) throw HttpException(this)
    return body() ?: throw SerializationException("Missing Core response body")
}

/** Never return a partial aggregate as a complete view. */
@Suppress("ThrowsCount") // An invalid page and either side of a suspended session-scoped read.
internal suspend fun <T> readCorePages(
    isCurrent: () -> Boolean = { true },
    load: suspend (Int) -> Pair<List<T>, Int>
): List<T> {
    val items = mutableListOf<T>()
    var page = 1
    do {
        if (!isCurrent()) throw kotlinx.coroutines.CancellationException("Session changed")
        val (batch, total) = load(page++)
        if (!isCurrent()) throw kotlinx.coroutines.CancellationException("Session changed")
        items += batch
        if (items.size >= total) break
        if (batch.isEmpty()) throw SerializationException("Incomplete Core pagination")
    } while (true)
    return items
}

/** First page establishes the size; at most four following GETs run together. */
internal suspend fun <T> readCorePagesConcurrent(
    isCurrent: () -> Boolean,
    key: (T) -> Any,
    load: suspend (Int) -> Pair<List<T>, Int>
): List<T> = coroutineScope {
    suspend fun read(page: Int): Pair<List<T>, Int> {
        if (!isCurrent()) throw kotlinx.coroutines.CancellationException("Session changed")
        val result = load(page)
        if (!isCurrent()) throw kotlinx.coroutines.CancellationException("Session changed")
        return result
    }
    val (first, total) = read(1)
    if (total < first.size || total < 0) throw SerializationException("Invalid Core total")
    if (total == 0) return@coroutineScope emptyList()
    if (first.isEmpty()) throw SerializationException("Incomplete Core pagination")
    val count = (total - 1) / first.size + 1
    val items = first.toMutableList()
    for (batch in (2..count).chunked(CoreReads.CONCURRENT)) {
        items += batch.map { page ->
            async {
                val (next, size) = read(page)
                val expected = minOf(first.size, total - (page - 1) * first.size)
                if (size != total || next.size != expected) {
                    throw SerializationException("Core changed or incomplete page")
                }
                next
            }
        }.awaitAll().flatten()
    }
    if (items.map(key).toSet().size != total) {
        throw SerializationException("Duplicate Core items during pagination")
    }
    items
}

private object CoreReads {
    const val CONCURRENT = 4
}
