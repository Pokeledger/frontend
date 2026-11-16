package ca.cstjean.pokeledger.data.binders.mock

import ca.cstjean.pokeledger.data.binders.remote.AddBinderItemDto
import ca.cstjean.pokeledger.data.binders.remote.BinderDto
import ca.cstjean.pokeledger.data.binders.remote.BinderEntryDto
import ca.cstjean.pokeledger.data.binders.remote.BinderListDto
import ca.cstjean.pokeledger.data.binders.remote.BinderOrderRequestDto
import ca.cstjean.pokeledger.data.binders.remote.BinderSummaryDto
import ca.cstjean.pokeledger.data.binders.remote.BindersApi
import ca.cstjean.pokeledger.data.binders.remote.CreateBinderDto
import ca.cstjean.pokeledger.data.binders.remote.DeletedBinderDto
import ca.cstjean.pokeledger.data.binders.remote.LineageCoverageDto
import ca.cstjean.pokeledger.data.binders.remote.RemovedEntryDto
import ca.cstjean.pokeledger.data.binders.remote.UpdateBinderDto
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockUserData
import ca.cstjean.pokeledger.data.common.mock.StoredBinder
import ca.cstjean.pokeledger.data.common.mock.StoredBinderEntry
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi.Companion.possessionDtos
import ca.cstjean.pokeledger.data.inventory.toDomain
import ca.cstjean.pokeledger.domain.binders.BinderColors
import ca.cstjean.pokeledger.domain.binders.BinderEntry
import ca.cstjean.pokeledger.domain.binders.BinderRules
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.binders.BinderSorting
import ca.cstjean.pokeledger.domain.binders.LineageIndex
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Simulated binders service (O3 and N1 of the plan, docs/api/binders-contract.md), enabled by
 * `pokeledger.mock.binders=true` (debug builds only). The binders belong to the signed-in account and are kept by
 * [MockServer]; the possessions placed in them are those of the simulated inventory, whose quantities are never
 * touched (RM-BND-03). Rules: one entry per card whatever the finish (N1.3), a colour of the palette or null, a
 * revision checked on every change, an order saved whole or not at all (O3.3). Binders saved before N1 with several
 * finishes of one card keep the copy marked as cover, else the first in the personal order (choice of the PO); the
 * other links go, never the possessions. Naming a binder `offline`, `servererror`, `toomany` or `unauthorized`
 * makes the save fail like that.
 */
@Suppress("TooManyFunctions") // One simulated service: a function per route and per rule.
class MockBindersApi(json: Json, private val server: MockServer, private val latencyMillis: Long) :
    BindersApi {
    private val responses = MockResponses(json)

    @Inject
    constructor(json: Json, server: MockServer) : this(json, server, DEFAULT_LATENCY_MILLIS)

    override suspend fun listBinders(cardId: String?, name: String?): Response<BinderListDto> =
        answer { data ->
            val search = name?.trim().orEmpty()
            val items = data.binders.filter {
                search.isEmpty() ||
                    it.name.contains(search, ignoreCase = true)
            }
                .sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
                .map { binder ->
                    val possessions = data.possessionIdsIn(binder)
                    summaryOf(binder, data).copy(
                        possessionIds = if (cardId == null) {
                            emptyList()
                        } else {
                            possessions.filter { data.cardIdOf(it) == cardId }
                        }
                    )
                }
            Response.success(BinderListDto(items))
        }

    override suspend fun getBinder(id: String, sort: String): Response<BinderDto> = answer { data ->
        val parsed = BinderSort.fromApi(sort)
        val binder = data.binders.firstOrNull { it.id == id }
        when {
            parsed == null -> invalidQuery("sort")
            binder == null -> notFound()
            else -> Response.success(data.dtoOf(binder, parsed))
        }
    }

    override suspend fun createBinder(body: CreateBinderDto): Response<BinderSummaryDto> {
        scenarioFailure<BinderSummaryDto>(body.name)?.let {
            delay(latencyMillis)
            return it
        }
        return answer { data ->
            val error = nameError(body.name)
            when {
                error != null -> responses.invalid("name", error)

                !BinderColors.isValid(body.color) -> responses.invalid("color", "INVALID")

                else -> {
                    val binder =
                        StoredBinder(
                            UUID.randomUUID().toString(),
                            body.name.trim(),
                            color = body.color
                        )
                    data.binders += binder
                    Response.success(HTTP_CREATED, summaryOf(binder, data))
                }
            }
        }
    }

    override suspend fun updateBinder(
        id: String,
        body: UpdateBinderDto
    ): Response<BinderSummaryDto> {
        scenarioFailure<BinderSummaryDto>(body.name)?.let {
            delay(latencyMillis)
            return it
        }
        return answer { data ->
            val index = data.binders.indexOfFirst { it.id == id }
            val error = nameError(body.name)
            when {
                index < 0 -> notFound()

                error != null -> responses.invalid("name", error)

                !BinderColors.isValid(body.color) -> responses.invalid("color", "INVALID")

                body.expectedRevision != data.binders[index].revision -> conflict()

                else -> {
                    val current = data.binders[index]
                    val changed = current.copy(
                        name = body.name.trim(),
                        color = body.color,
                        revision = current.revision + 1
                    )
                    data.binders[index] = changed
                    Response.success(summaryOf(changed, data))
                }
            }
        }
    }

    // Only the binder goes: the possessions it held stay in the inventory (RM-BND-02).
    override suspend fun deleteBinder(id: String): Response<DeletedBinderDto> = answer { data ->
        if (data.binders.removeAll {
                it.id == id
            }
        ) {
            Response.success(DeletedBinderDto(id))
        } else {
            notFound()
        }
    }

    override suspend fun addItem(id: String, body: AddBinderItemDto): Response<BinderEntryDto> =
        answer { data ->
            val index = data.binders.indexOfFirst { it.id == id }
            val possession = data.possessionDtos().firstOrNull { it.id == body.itemId }
            val binder = data.binders.getOrNull(index)
            when {
                binder == null -> notFound()

                possession == null -> responses.error(
                    MockResponses.HTTP_NOT_FOUND,
                    "ITEM_NOT_FOUND"
                )

                body.expectedRevision != binder.revision -> conflict()

                // N1.3: one entry per card, even in another finish.
                data.possessionIdsIn(binder).any { data.cardIdOf(it) == possession.card.id } ->
                    responses.error(MockResponses.HTTP_CONFLICT, "CARD_ALREADY_IN_BINDER")

                else -> {
                    val entry = StoredBinderEntry(UUID.randomUUID().toString(), possession.id)
                    data.binders[index] =
                        binder.copy(
                            entries = binder.entries + entry,
                            revision = binder.revision + 1
                        )
                    Response.success(
                        HTTP_CREATED,
                        BinderEntryDto(
                            entry.id,
                            possession,
                            binder.entries.size + 1
                        )
                    )
                }
            }
        }

    override suspend fun removeItem(
        id: String,
        itemId: String,
        expectedRevision: Int
    ): Response<RemovedEntryDto> = answer { data ->
        val index = data.binders.indexOfFirst { it.id == id }
        val binder = data.binders.getOrNull(index)
        val entry = binder?.entries?.firstOrNull { it.possessionId == itemId }
        when {
            binder == null -> notFound()

            entry == null -> responses.error(MockResponses.HTTP_NOT_FOUND, "ITEM_NOT_FOUND")

            expectedRevision != binder.revision -> conflict()

            else -> {
                data.binders[index] = binder.copy(
                    entries = binder.entries.filterNot { it.id == entry.id },
                    revision = binder.revision + 1
                )
                Response.success(RemovedEntryDto(entry.id))
            }
        }
    }

    // O3.3: every entry exactly once, saved whole or not at all.
    override suspend fun reorder(id: String, body: BinderOrderRequestDto): Response<BinderDto> =
        answer { data ->
            val index = data.binders.indexOfFirst { it.id == id }
            val binder = data.binders.getOrNull(index)
            when {
                binder == null -> notFound()

                body.expectedRevision != binder.revision -> conflict()

                body.entryIds.size != binder.entries.size ||
                    body.entryIds.toSet() != binder.entries.map { it.id }.toSet() ->
                    responses.error(
                        MockResponses.HTTP_BAD_REQUEST,
                        "INVALID_ORDER",
                        "entryIds" to "INVALID"
                    )

                else -> {
                    val byId = binder.entries.associateBy { it.id }
                    val reordered = binder.copy(
                        entries = body.entryIds.map { byId.getValue(it) },
                        revision = binder.revision + 1
                    )
                    data.binders[index] = reordered
                    Response.success(data.dtoOf(reordered, BinderSort.CUSTOM))
                }
            }
        }

    /** Runs [block] on the data of the account, after keeping one entry per card in its binders. */
    private suspend fun <T> answer(block: (MockUserData) -> Response<T>): Response<T> {
        delay(latencyMillis)
        return server.asUser { data ->
            data.keepOneEntryPerCard()
            block(data)
        } ?: responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")
    }

    private fun nameError(name: String): String? = BinderRules.nameError(name)?.name

    private fun summaryOf(binder: StoredBinder, data: MockUserData) = BinderSummaryDto(
        id = binder.id,
        name = binder.name,
        cardCount = data.possessionIdsIn(binder).size,
        color = binder.color,
        revision = binder.revision
    )

    // The entries whose possession still exists, in the personal order.
    private fun MockUserData.possessionIdsIn(binder: StoredBinder): List<String> {
        val owned = possessions.map { it.id }.toSet()
        return binder.entries.map { it.possessionId }.filter { it in owned }
    }

    private fun MockUserData.cardIdOf(possessionId: String): String? =
        possessions.firstOrNull { it.id == possessionId }?.cardId

    // The sort is the domain's, so the mock and the tests of the rules never disagree.
    private fun MockUserData.dtoOf(binder: StoredBinder, sort: BinderSort): BinderDto {
        val possessions = possessionDtos().associateBy { it.id }
        val dtos = binder.entries.mapNotNull { entry ->
            possessions[entry.possessionId]?.let { entry.id to it }
        }.mapIndexed { index, (id, possession) -> BinderEntryDto(id, possession, index + 1) }
        val domain = dtos.mapNotNull { dto -> dto.toDomainEntry() }
        val sorted = BinderSorting.sort(domain, sort, lineage)
        val byId = dtos.associateBy { it.id }
        val coverage = BinderSorting.coverage(domain, lineage).takeIf { sort == BinderSort.LINEAGE }
        return BinderDto(
            id = binder.id,
            name = binder.name,
            sort = sort.apiValue,
            entries = sorted.map { byId.getValue(it.id) },
            coverage = coverage?.let { LineageCoverageDto(it.known, it.total) },
            color = binder.color,
            revision = binder.revision
        )
    }

    private fun BinderEntryDto.toDomainEntry(): BinderEntry? =
        possession.toDomain()?.let { BinderEntry(id, it, position) }

    private fun <T> notFound(): Response<T> =
        responses.error(MockResponses.HTTP_NOT_FOUND, "BINDER_NOT_FOUND")

    private fun <T> conflict(): Response<T> =
        responses.error(MockResponses.HTTP_CONFLICT, "REVISION_CONFLICT")

    private fun <T> invalidQuery(field: String): Response<T> =
        responses.error(MockResponses.HTTP_BAD_REQUEST, "INVALID_QUERY", field to "INVALID")

    private fun <T> scenarioFailure(name: String): Response<T>? = when (name.trim().lowercase()) {
        MockCatalogData.OFFLINE -> throw IOException("Simulated failure")

        MockCatalogData.SERVER_ERROR ->
            responses.error(MockResponses.HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")

        MockCatalogData.TOO_MANY_REQUESTS ->
            responses.error(MockResponses.HTTP_TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS")

        MockCatalogData.UNAUTHORIZED -> responses.error(
            MockResponses.HTTP_UNAUTHORIZED,
            "UNAUTHORIZED"
        )

        else -> null
    }

    private companion object {
        const val DEFAULT_LATENCY_MILLIS = 450L
        const val HTTP_CREATED = 201

        /** What the simulated catalog knows about evolution lines. */
        val lineage: LineageIndex by lazy {
            LineageIndex(MockCatalogData.cards.map { it.toDomain() })
        }
    }
}

/**
 * Migration of binders saved before N1.3 (several finishes of one card): per card, the copy marked as cover is kept
 * when the binder holds it, else the first in the personal order. The other links are removed, the possessions stay.
 */
internal fun MockUserData.keepOneEntryPerCard() {
    val cardOf = possessions.associate { it.id to it.cardId }
    val covers = possessions.filter { it.cover }.map { it.id }.toSet()
    binders.replaceAll { binder ->
        val byCard = binder.entries.groupBy { cardOf[it.possessionId] }
        val kept = byCard.flatMap { (card, entries) ->
            if (card == null || entries.size == 1) {
                entries
            } else {
                listOf(entries.firstOrNull { it.possessionId in covers } ?: entries.first())
            }
        }.map { it.id }.toSet()
        if (kept.size == binder.entries.size) {
            binder
        } else {
            binder.copy(
                entries = binder.entries.filter { it.id in kept },
                revision =
                    binder.revision + 1
            )
        }
    }
}
