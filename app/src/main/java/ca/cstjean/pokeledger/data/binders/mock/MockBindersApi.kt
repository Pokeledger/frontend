package ca.cstjean.pokeledger.data.binders.mock

import ca.cstjean.pokeledger.data.binders.remote.AddToBinderRequestDto
import ca.cstjean.pokeledger.data.binders.remote.BinderDto
import ca.cstjean.pokeledger.data.binders.remote.BinderEntryDto
import ca.cstjean.pokeledger.data.binders.remote.BinderListDto
import ca.cstjean.pokeledger.data.binders.remote.BinderNameRequestDto
import ca.cstjean.pokeledger.data.binders.remote.BinderOrderRequestDto
import ca.cstjean.pokeledger.data.binders.remote.BinderSummaryDto
import ca.cstjean.pokeledger.data.binders.remote.BindersApi
import ca.cstjean.pokeledger.data.binders.remote.DeletedBinderDto
import ca.cstjean.pokeledger.data.binders.remote.LineageCoverageDto
import ca.cstjean.pokeledger.data.binders.remote.RemovedEntryDto
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockUserData
import ca.cstjean.pokeledger.data.common.mock.StoredBinder
import ca.cstjean.pokeledger.data.common.mock.StoredBinderEntry
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi.Companion.possessionDtos
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import ca.cstjean.pokeledger.data.inventory.toDomain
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
 * Simulated binders service, enabled by `pokeledger.mock.binders=true` (debug builds only). The binders belong
 * to the signed-in account and are kept by [MockServer], so they survive a restart; the possessions placed
 * in them are the ones of the simulated inventory, whose quantities are never touched (RM-BND-03, RM-BND-08).
 * It applies the rules of binders-contract.md: a possession is placed once in a binder, the personal order
 * is saved while the sorts by number and by lineage are only views, removing a possession from the inventory
 * takes it out of every binder, invalid requests change nothing, no session answers `401`. Naming a binder
 * `offline`, `servererror`, `toomany` or `unauthorized` makes the save fail like that. Delete this package
 * once the real service is deployed.
 */
@Suppress("TooManyFunctions") // One simulated service: a function per route and per rule.
class MockBindersApi(json: Json, private val server: MockServer, private val latencyMillis: Long) :
    BindersApi {
    private val responses = MockResponses(json)

    @Inject
    constructor(json: Json, server: MockServer) : this(json, server, DEFAULT_LATENCY_MILLIS)

    override suspend fun listBinders(cardId: String?, name: String?): Response<BinderListDto> {
        delay(latencyMillis)
        return server.asUser { data ->
            val search = name?.trim().orEmpty()
            val items = data.binders.filter {
                search.isEmpty() || it.name.contains(search, ignoreCase = true)
            }.sortedBy { it.name.lowercase() }.map { binder ->
                val possessions = data.possessionIdsIn(binder)
                BinderSummaryDto(
                    id = binder.id,
                    name = binder.name,
                    cardCount = possessions.size,
                    possessionIds = if (cardId == null) {
                        emptyList()
                    } else {
                        possessions.filter { data.cardIdOf(it) == cardId }
                    }
                )
            }
            Response.success(BinderListDto(items))
        } ?: unauthorized()
    }

    override suspend fun getBinder(id: String, sort: String): Response<BinderDto> {
        delay(latencyMillis)
        val parsed = BinderSort.fromApi(sort)
        return server.asUser { data ->
            val binder = data.binders.firstOrNull { it.id == id }
            when {
                parsed == null -> responses.invalid("sort", "INVALID")
                binder == null -> notFound()
                else -> Response.success(data.dtoOf(binder, parsed))
            }
        } ?: unauthorized()
    }

    override suspend fun createBinder(body: BinderNameRequestDto): Response<BinderSummaryDto> {
        delay(latencyMillis)
        return scenarioFailure(body.name) ?: server.asUser { data ->
            nameError(body.name)?.let { return@asUser responses.invalid("name", it) }
            val binder = StoredBinder(UUID.randomUUID().toString(), body.name.trim())
            data.binders += binder
            Response.success(HTTP_CREATED, summaryOf(binder, data))
        } ?: unauthorized()
    }

    override suspend fun renameBinder(
        id: String,
        body: BinderNameRequestDto
    ): Response<BinderSummaryDto> {
        delay(latencyMillis)
        scenarioFailure<BinderSummaryDto>(body.name)?.let { return it }
        return server.asUser { data ->
            val index = data.binders.indexOfFirst { it.id == id }
            val error = nameError(body.name)
            when {
                index < 0 -> notFound()

                error != null -> responses.invalid("name", error)

                else -> {
                    val renamed = data.binders[index].copy(name = body.name.trim())
                    data.binders[index] = renamed
                    Response.success(summaryOf(renamed, data))
                }
            }
        } ?: unauthorized()
    }

    // Only the binder goes: the possessions it held stay in the inventory (RM-BND-02).
    override suspend fun deleteBinder(id: String): Response<DeletedBinderDto> {
        delay(latencyMillis)
        return server.asUser { data ->
            if (data.binders.removeAll { it.id == id }) {
                Response.success(DeletedBinderDto(id))
            } else {
                notFound()
            }
        } ?: unauthorized()
    }

    override suspend fun addCard(
        id: String,
        body: AddToBinderRequestDto
    ): Response<BinderEntryDto> {
        delay(latencyMillis)
        return server.asUser { data ->
            val index = data.binders.indexOfFirst { it.id == id }
            val possession = data.possessionDtos().firstOrNull { it.id == body.possessionId }
            when {
                index < 0 -> notFound()

                possession == null ->
                    responses.error(MockResponses.HTTP_NOT_FOUND, "POSSESSION_NOT_FOUND")

                data.binders[index].entries.any { it.possessionId == body.possessionId } ->
                    responses.error(MockResponses.HTTP_CONFLICT, "ALREADY_IN_BINDER")

                else -> {
                    val entry = StoredBinderEntry(UUID.randomUUID().toString(), possession.id)
                    val binder = data.binders[index]
                    data.binders[index] = binder.copy(entries = binder.entries + entry)
                    Response.success(
                        HTTP_CREATED,
                        BinderEntryDto(entry.id, possession, binder.entries.size + 1)
                    )
                }
            }
        } ?: unauthorized()
    }

    override suspend fun removeCard(id: String, entryId: String): Response<RemovedEntryDto> {
        delay(latencyMillis)
        return server.asUser { data ->
            val index = data.binders.indexOfFirst { it.id == id }
            when {
                index < 0 -> notFound()

                data.binders[index].entries.none { it.id == entryId } ->
                    responses.error(MockResponses.HTTP_NOT_FOUND, "ENTRY_NOT_FOUND")

                else -> {
                    val binder = data.binders[index]
                    data.binders[index] =
                        binder.copy(entries = binder.entries.filterNot { it.id == entryId })
                    Response.success(RemovedEntryDto(entryId))
                }
            }
        } ?: unauthorized()
    }

    override suspend fun reorder(id: String, body: BinderOrderRequestDto): Response<BinderDto> {
        delay(latencyMillis)
        return server.asUser { data ->
            val index = data.binders.indexOfFirst { it.id == id }
            val binder = data.binders.getOrNull(index)
            when {
                binder == null -> notFound()

                // The order has to list exactly the cards the binder holds, each once.
                body.entryIds.size != binder.entries.size ||
                    body.entryIds.toSet() != binder.entries.map { it.id }.toSet() ->
                    responses.error(MockResponses.HTTP_CONFLICT, "ORDER_MISMATCH")

                else -> {
                    val byId = binder.entries.associateBy { it.id }
                    val reordered = binder.copy(entries = body.entryIds.map { byId.getValue(it) })
                    data.binders[index] = reordered
                    Response.success(data.dtoOf(reordered, BinderSort.CUSTOM))
                }
            }
        } ?: unauthorized()
    }

    private fun nameError(name: String): String? = BinderRules.nameError(name)?.name

    private fun summaryOf(binder: StoredBinder, data: MockUserData) =
        BinderSummaryDto(binder.id, binder.name, data.possessionIdsIn(binder).size)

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
            coverage = coverage?.let { LineageCoverageDto(it.known, it.total) }
        )
    }

    private fun BinderEntryDto.toDomainEntry(): BinderEntry? =
        possession.toDomain()?.let { BinderEntry(id, it, position) }

    private fun <T> notFound(): Response<T> =
        responses.error(MockResponses.HTTP_NOT_FOUND, "BINDER_NOT_FOUND")

    private fun <T> unauthorized(): Response<T> =
        responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")

    private fun <T> scenarioFailure(name: String): Response<T>? = when (name.trim().lowercase()) {
        MockCatalogData.OFFLINE -> throw IOException("Simulated failure")

        MockCatalogData.SERVER_ERROR ->
            responses.error(MockResponses.HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")

        MockCatalogData.TOO_MANY_REQUESTS ->
            responses.error(MockResponses.HTTP_TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS")

        MockCatalogData.UNAUTHORIZED -> unauthorized()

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
