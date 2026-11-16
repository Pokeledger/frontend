package ca.cstjean.pokeledger.data.collection.mock

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData.isSecret
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.collection.remote.CollectionStatisticsDto
import ca.cstjean.pokeledger.data.collection.remote.CollectionToolsApi
import ca.cstjean.pokeledger.data.collection.remote.ConfirmImportDto
import ca.cstjean.pokeledger.data.collection.remote.ImportPreviewDto
import ca.cstjean.pokeledger.data.collection.remote.ImportPreviewSummaryDto
import ca.cstjean.pokeledger.data.collection.remote.ImportResultDto
import ca.cstjean.pokeledger.data.collection.remote.ImportRowDto
import ca.cstjean.pokeledger.data.collection.remote.RarityStatisticDto
import ca.cstjean.pokeledger.data.collection.remote.SetStatisticDto
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockUserData
import ca.cstjean.pokeledger.data.common.mock.StoredImport
import ca.cstjean.pokeledger.data.common.mock.StoredPossession
import ca.cstjean.pokeledger.data.goals.remote.GoalProgressDto
import ca.cstjean.pokeledger.data.history.remote.ImportSummaryDto
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi.Companion.cardOf
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.collection.ImportLimits
import java.io.IOException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okio.Buffer
import retrofit2.Response

/**
 * Simulated import and statistics (N2, docs/api/collection-tools-contract.md). The import is cumulative, never a
 * replacement: recognized lines are added per card and finish, the other lines are reported with a reason, and a
 * confirmed preview gives the same result when replayed. With the inventory on Core, [syncInventory] reads the real
 * stock first and [remoteAdd] writes each addition through Core main (no atomic import there yet: a failure in the
 * middle is reported as such, never as a success).
 */
@Suppress("TooManyFunctions") // One function per route and per rule of the import.
class MockCollectionToolsApi(
    json: Json,
    private val server: MockServer,
    private val latencyMillis: Long,
    private val syncInventory: suspend () -> Unit = {},
    private val remoteAdd: (
        suspend (
            cardId: String,
            finish: String,
            quantity: Int
        ) -> Boolean
    )? = null,
    private val clock: () -> Long = System::currentTimeMillis
) : CollectionToolsApi {
    @Inject
    constructor(json: Json, server: MockServer) : this(json, server, DEFAULT_LATENCY_MILLIS)

    private val responses = MockResponses(json)
    private val jsonKept = json

    /** The same API over the real inventory of Core main. */
    fun withInventory(sync: suspend () -> Unit, add: suspend (String, String, Int) -> Boolean) =
        MockCollectionToolsApi(jsonKept, server, latencyMillis, sync, add, clock)

    override suspend fun preview(
        file: MultipartBody.Part,
        format: RequestBody
    ): Response<ImportPreviewDto> {
        delay(latencyMillis)
        syncInventory()
        val text = Buffer().also { file.body.writeTo(it) }.readUtf8()
        val formatName = Buffer().also { format.writeTo(it) }.readUtf8()
        val lines = text.lineSequence().toList().dropLastWhile { it.isBlank() }
        return when {
            formatName != ImportLimits.FORMAT ->
                responses.error(HTTP_UNSUPPORTED, "UNSUPPORTED_IMPORT_FORMAT")

            file.body.contentLength() > ImportLimits.MAX_BYTES ||
                lines.size - 1 > ImportLimits.MAX_LINES ->
                responses.error(HTTP_TOO_LARGE, "IMPORT_TOO_LARGE")

            lines.isEmpty() || !lines.first().removePrefix(BOM).startsWith(HEADER_START) ->
                responses.error(
                    MockResponses.HTTP_BAD_REQUEST,
                    "INVALID_IMPORT",
                    "file" to "HEADER"
                )

            else -> server.asUser { data -> data.preview(lines.drop(1)) }
                ?: responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")
        }
    }

    private fun MockUserData.preview(lines: List<String>): Response<ImportPreviewDto> {
        val existing = mutableMapOf<String, Int>()
        val additions = mutableMapOf<String, Int>()
        val rows = lines.mapIndexedNotNull { index, line ->
            if (line.isBlank()) null else readRow(index + 2, line, existing, additions)
        }
        val ignored = rows.count { it.status != RECOGNIZED }
        val stored = StoredImport(
            id = UUID.randomUUID().toString(),
            revision = 1,
            expiresAtMillis = clock() + EXPIRY_MILLIS,
            additions = additions,
            existing = existing,
            ignored = ignored
        )
        imports[stored.id] = stored
        val summary = ImportPreviewSummaryDto(
            validRows = rows.count { it.status == RECOGNIZED },
            unrecognized = rows.count { it.status == UNRECOGNIZED },
            invalidRows = rows.count { it.status == INVALID },
            copiesToAdd = additions.values.sumOf { it.toLong() }
        )
        return Response.success(
            HTTP_CREATED,
            ImportPreviewDto(
                stored.id,
                stored.revision,
                Instant.ofEpochMilli(stored.expiresAtMillis).toString(),
                rows,
                summary
            )
        )
    }

    // One line of `pokeledger_card_id,finish,quantity,...`: the external columns are ignored (no matching invented).
    private fun MockUserData.readRow(
        line: Int,
        text: String,
        existing: MutableMap<String, Int>,
        additions: MutableMap<String, Int>
    ): ImportRowDto {
        val columns = csvColumns(text)
        val cardId = columns.getOrNull(0)?.trim().orEmpty()
        val finish = columns.getOrNull(1)?.trim()?.lowercase().orEmpty()
        val quantity = columns.getOrNull(2)?.trim()?.toIntOrNull()
        val card = cardId.takeIf { it.isNotEmpty() }?.let { cardOf(it) }?.takeUnless { it.isLocal }
        val reason = rowProblem(columns.size, finish, quantity, card)
        if (reason != null || card == null || quantity == null) {
            return ImportRowDto(
                line,
                card,
                Finish.fromApi(finish)?.apiValue,
                quantity,
                status = reason!!.second,
                reasonCode = reason.first
            )
        }
        val key = "${card.id}|$finish"
        val before = existing.getOrPut(key) { quantityOf(card.id, finish) }
        val after = before.toLong() + (additions[key] ?: 0) + quantity
        return if (after > Int.MAX_VALUE) {
            ImportRowDto(
                line,
                card,
                finish,
                quantity,
                status = INVALID,
                reasonCode = "INVALID_QUANTITY"
            )
        } else {
            additions[key] = (additions[key] ?: 0) + quantity
            ImportRowDto(
                line,
                card,
                finish,
                quantity,
                (after - quantity).toInt(),
                after.toInt(),
                RECOGNIZED
            )
        }
    }

    private fun rowProblem(
        columnCount: Int,
        finish: String,
        quantity: Int?,
        card: CatalogCardDto?
    ): Pair<String, String>? = when {
        columnCount < MIN_COLUMNS -> "MISSING_COLUMNS" to INVALID
        Finish.fromApi(finish) == null -> "INVALID_FINISH" to INVALID
        quantity == null || quantity <= 0 -> "INVALID_QUANTITY" to INVALID
        card == null -> "CARD_NOT_FOUND" to UNRECOGNIZED
        finish !in card.availableFinishes -> "FINISH_NOT_AVAILABLE" to INVALID
        else -> null
    }

    override suspend fun confirm(
        importId: String,
        body: ConfirmImportDto
    ): Response<ImportResultDto> {
        delay(latencyMillis)
        syncInventory()
        val checked = server.asUser { data -> data.check(importId, body.previewRevision) }
            ?: return responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")
        return when (checked) {
            is Checked.Refused -> checked.response

            is Checked.Done -> Response.success(
                ImportResultDto(importId, "completed", checked.summary)
            )

            is Checked.Ready -> apply(checked.stored)
        }
    }

    private sealed interface Checked {
        data class Refused(val response: Response<ImportResultDto>) : Checked
        data class Done(val summary: ImportSummaryDto) : Checked
        data class Ready(val stored: StoredImport) : Checked
    }

    private fun MockUserData.check(importId: String, revision: Int): Checked {
        val stored = imports[importId]
        val previous = stored?.result
        return when {
            stored == null -> Checked.Refused(
                responses.error(MockResponses.HTTP_NOT_FOUND, "IMPORT_NOT_FOUND")
            )

            // N2.2: the same confirmation replayed gives the same result, without adding again.
            previous != null -> Checked.Done(previous)

            stored.revision != revision ||
                stored.existing.any { (key, before) -> quantityOf(key) != before } ->
                Checked.Refused(
                    responses.error(MockResponses.HTTP_CONFLICT, "IMPORT_PREVIEW_STALE")
                )

            clock() > stored.expiresAtMillis ->
                Checked.Refused(responses.error(HTTP_GONE, "IMPORT_PREVIEW_EXPIRED"))

            else -> Checked.Ready(stored)
        }
    }

    private suspend fun apply(stored: StoredImport): Response<ImportResultDto> {
        val summary = ImportSummaryDto(
            copiesAdded = stored.additions.values.sumOf { it.toLong() },
            cardsCreated = stored.additions.keys.count { (stored.existing[it] ?: 0) == 0 },
            cardsUpdated = stored.additions.keys.count { (stored.existing[it] ?: 0) > 0 },
            unrecognized = stored.ignored
        )
        val remote = remoteAdd
        if (remote != null) {
            val applied = stored.additions.all { (key, quantity) ->
                val (cardId, finish) = key.split('|')
                // A write without an answer may have been applied: it counts as a partial import too.
                try {
                    remote(cardId, finish, quantity)
                } catch (_: IOException) {
                    false
                } catch (_: SerializationException) {
                    false
                }
            }
            if (!applied) {
                return responses.error(
                    MockResponses.HTTP_INTERNAL_ERROR,
                    "IMPORT_PARTIAL"
                )
            }
        }
        return server.asUser { data ->
            if (remote == null) data.addAll(stored.additions)
            data.imports[stored.id] = stored.copy(result = summary)
            data.recordImport(summary, clock())
            Response.success(ImportResultDto(stored.id, "completed", summary))
        } ?: responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")
    }

    // Cumulative: copies are added to the possession of the same card and finish, or a new one is created.
    private fun MockUserData.addAll(additions: Map<String, Int>) {
        additions.forEach { (key, quantity) ->
            val (cardId, finish) = key.split('|')
            val index = possessions.indexOfFirst { it.cardId == cardId && it.finish == finish }
            if (index < 0) {
                possessions +=
                    StoredPossession(UUID.randomUUID().toString(), cardId, finish, quantity)
            } else {
                possessions[index] =
                    possessions[index].copy(quantity = possessions[index].quantity + quantity)
            }
        }
    }

    override suspend fun statistics(
        setId: String?,
        rarity: String?,
        finish: String?
    ): Response<CollectionStatisticsDto> {
        delay(latencyMillis)
        syncInventory()
        if (finish != null && Finish.fromApi(finish) == null) {
            return responses.error(
                MockResponses.HTTP_BAD_REQUEST,
                "INVALID_QUERY",
                "finish" to "INVALID"
            )
        }
        return server.asUser(persist = false) { data ->
            val owned = data.possessions.mapNotNull { stored ->
                data.cardOf(stored.cardId)?.let {
                    stored to
                        it
                }
            }
                .filter { (_, card) ->
                    setId == null || (if (setId == PERSONAL) card.isLocal else card.setId == setId)
                }
                .filter { (_, card) ->
                    rarity == null ||
                        card.rarity.equals(rarity, ignoreCase = true)
                }
                .filter { (stored, _) -> finish == null || stored.finish == finish }
            Response.success(statisticsOf(owned, data.remoteCatalog))
        } ?: responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")
    }

    private fun statisticsOf(
        owned: List<Pair<StoredPossession, CatalogCardDto>>,
        remoteCatalog: Boolean
    ): CollectionStatisticsDto {
        val byRarity = owned.groupBy { it.second.rarity }.map { (rarity, items) ->
            RarityStatisticDto(
                rarity,
                items.sumOf {
                    it.first.quantity.toLong()
                },
                items.distinctBy { it.second.id }.size
            )
        }.sortedWith(compareBy({ it.rarity == null }, { it.rarity }))
        // Completion needs every card of an extension: known for the simulated catalog only (no total invented).
        val ownedIds = owned.map { it.second.id }.toSet()
        val sets = if (remoteCatalog) {
            emptyList()
        } else {
            owned.mapNotNull { it.second.setId }.distinct().mapNotNull { id ->
                val set = MockCatalogData.sets.firstOrNull { it.id == id } ?: return@mapNotNull null
                val cards = MockCatalogData.cards.filter { it.setId == id }
                val (secret, base) = cards.partition { it.isSecret() }
                SetStatisticDto(
                    id,
                    set.name,
                    progress(base, ownedIds),
                    progress(secret, ownedIds).takeIf {
                        secret.isNotEmpty()
                    }
                )
            }.sortedBy { it.setName.lowercase() }
        }
        return CollectionStatisticsDto(
            copies = owned.sumOf { it.first.quantity.toLong() },
            distinctCards = owned.distinctBy { it.second.id }.size,
            references = owned.size,
            duplicates = owned.sumOf { (it.first.quantity - 1).coerceAtLeast(0).toLong() },
            byRarity = byRarity,
            sets = sets
        )
    }

    // Provisional rule (to validate with the backend): one copy per card of the extension.
    private fun progress(cards: List<CatalogCardDto>, owned: Set<String>): GoalProgressDto {
        val done = cards.count { it.id in owned }
        return GoalProgressDto(done, cards.size, done, cards.size, cards.size - done)
    }

    private fun MockUserData.quantityOf(cardId: String, finish: String): Int =
        possessions.firstOrNull { it.cardId == cardId && it.finish == finish }?.quantity ?: 0

    private fun MockUserData.quantityOf(key: String): Int {
        val (cardId, finish) = key.split('|')
        return quantityOf(cardId, finish)
    }

    private companion object {
        const val DEFAULT_LATENCY_MILLIS = 600L
        const val EXPIRY_MILLIS = 30L * 60 * 1000
        const val HEADER_START = "pokeledger_card_id,finish,quantity"
        const val BOM = ""
        const val MIN_COLUMNS = 3
        const val PERSONAL = "personal"
        const val HTTP_CREATED = 201
        const val HTTP_GONE = 410
        const val HTTP_TOO_LARGE = 413
        const val HTTP_UNSUPPORTED = 415
        const val RECOGNIZED = "recognized"
        const val UNRECOGNIZED = "unrecognized"
        const val INVALID = "invalid"

        /** Splits one CSV line, with `"` quoting and `""` escapes (the export format). */
        fun csvColumns(line: String): List<String> {
            val columns = mutableListOf<String>()
            val current = StringBuilder()
            var quoted = false
            var index = 0
            while (index < line.length) {
                val char = line[index]
                when {
                    quoted && char == '"' && line.getOrNull(index + 1) == '"' -> {
                        current.append('"')
                        index++
                    }

                    char == '"' -> quoted = !quoted

                    char == ',' && !quoted -> {
                        columns += current.toString()
                        current.clear()
                    }

                    else -> current.append(char)
                }
                index++
            }
            columns += current.toString()
            return columns
        }
    }
}
