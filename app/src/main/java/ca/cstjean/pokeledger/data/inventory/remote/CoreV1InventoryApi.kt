package ca.cstjean.pokeledger.data.inventory.remote

import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1LocalItem
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1LocalRoutes
import ca.cstjean.pokeledger.data.common.coreV1Response
import ca.cstjean.pokeledger.data.common.mock.MockIdentity
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.StoredPossession
import ca.cstjean.pokeledger.data.common.readCorePagesConcurrent
import ca.cstjean.pokeledger.data.common.requiredBody
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.mock.MockPhotos
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response

/** Existing writes go to Core. Photos/cover remain explicitly simulated until their routes ship. */
@Suppress("TooManyFunctions", "LongParameterList") // Released routes and explicit mock boundaries.
class CoreV1InventoryApi(
    private val remote: InventoryApi,
    private val pending: InventoryApi,
    private val server: MockServer,
    private val local: CoreV1LocalRoutes,
    private val exporter: InventoryApi = pending,
    private val catalog: CoreV1CatalogApi? = null
) : InventoryApi by pending {
    private val usesSimulation: Boolean get() = pending is MockInventoryApi ||
        exporter is MockInventoryApi

    override suspend fun exportInventory(): Response<ResponseBody> = coreV1Response {
        if (exporter is MockInventoryApi) syncForMocks()
        exporter.exportInventory().requiredBody()
    }

    override suspend fun uploadPhoto(
        id: String,
        image: MultipartBody.Part
    ): Response<PossessionDto> = pendingPhoto(id) { pending.uploadPhoto(id, image) }

    override suspend fun removePhoto(id: String): Response<PossessionDto> =
        pendingPhoto(id) { pending.removePhoto(id) }

    override suspend fun setCover(id: String): Response<PossessionDto> =
        pendingPhoto(id) { pending.setCover(id) }

    private suspend fun pendingPhoto(
        id: String,
        call: suspend () -> Response<PossessionDto>
    ): Response<PossessionDto> = coreV1Response {
        val identity = server.currentIdentity()
        if (pending is MockInventoryApi) {
            syncForMocks()
            if (server.currentIdentity() != identity) {
                throw kotlinx.coroutines.CancellationException("Session changed")
            }
            val exists =
                server.asUser(identity) { data -> data.possessions.any { it.id == id } } == true
            if (!exists) {
                return@coreV1Response MockResponses(kotlinx.serialization.json.Json)
                    .error<PossessionDto>(
                        MockResponses.HTTP_NOT_FOUND,
                        "ITEM_NOT_FOUND"
                    ).requiredBody()
            }
        }
        call().requiredBody()
    }

    override suspend fun listItems(
        page: Int,
        pageSize: Int,
        name: String?,
        setId: String?,
        rarity: String?,
        finish: String?,
        cardId: String?,
        nationalPokedexNumber: Int?,
        quantity: Int?,
        minQuantity: Int?,
        sort: String?
    ): Response<PossessionPageDto> {
        val identity = server.currentIdentity()
        return coreV1Response {
            val result = remote.listItems(
                page, pageSize, name, setId, rarity, finish, cardId, nationalPokedexNumber,
                quantity, minQuantity, sort
            ).requiredBody()
            result.copy(items = remember(result.items, identity))
        }
    }

    @Suppress("LongParameterList") // The released inventory filters, forwarded unchanged.
    private suspend fun all(
        name: String?,
        setId: String?,
        rarity: String?,
        finish: String?,
        nationalPokedexNumber: Int?,
        quantity: Int?,
        minQuantity: Int?
    ): List<PossessionDto> {
        val identity = server.currentIdentity()
        return readCorePagesConcurrent(isCurrent = {
            server.currentIdentity() == identity
        }, key = { it.id }) { page ->
            val result = listItems(
                page, PAGE_SIZE, name, setId, rarity, finish, null, nationalPokedexNumber,
                quantity, minQuantity, "set"
            ).requiredBody()
            result.items to result.total
        }
    }

    suspend fun syncForMocks() {
        val identity = server.currentIdentity()
        val items = all(null, null, null, null, null, null, null)
        remember(items, identity, forMock = true)
        val ids = items.map { it.id }.toSet()
        server.asUser(identity, persist = false) { data ->
            data.possessions.removeAll {
                it.id !in
                    ids
            }
        }
    }

    override suspend fun summary(
        name: String?,
        setId: String?,
        rarity: String?,
        finish: String?,
        nationalPokedexNumber: Int?,
        quantity: Int?,
        minQuantity: Int?
    ): Response<CollectionSummaryDto> = coreV1Response {
        val items = all(name, setId, rarity, finish, nationalPokedexNumber, quantity, minQuantity)
        CollectionSummaryDto(
            items.sumOf { it.quantity.toLong() },
            items.distinctBy { it.card.id }.size,
            items.sumOf { it.duplicates.toLong() }
        )
    }

    override suspend fun listSets(
        page: Int,
        pageSize: Int,
        name: String?,
        rarity: String?,
        finish: String?,
        nationalPokedexNumber: Int?,
        quantity: Int?,
        minQuantity: Int?,
        sort: String?
    ): Response<SetShelfPageDto> = coreV1Response {
        val shelves = all(name, null, rarity, finish, nationalPokedexNumber, quantity, minQuantity)
            .groupBy { it.card.setId }.map { (setId, possessions) ->
                val cards = possessions.groupBy { it.card.id }.values.toList()
                SetShelfDto(
                    setId,
                    possessions.first().card.setName,
                    cards.size,
                    cards.take(PREVIEW_CARDS).flatten()
                )
            }
        val byName =
            compareBy<SetShelfDto>({ it.setId == null }, { it.setName.orEmpty().lowercase() })
        val order = when (sort) {
            "cards" -> compareByDescending<SetShelfDto> { it.cardCount }.then(byName)
            "cards_asc" -> compareBy<SetShelfDto> { it.cardCount }.then(byName)
            else -> byName
        }
        SetShelfPageDto(
            shelves.sortedWith(order).drop((page - 1) * pageSize).take(pageSize),
            page,
            pageSize,
            shelves.size
        )
    }

    suspend fun addLocal(body: CoreV1LocalItem): Response<PossessionDto> {
        val identity = server.currentIdentity()
        return try {
            coreV1Response {
                remember(
                    listOf(
                        local.add(
                            body.copy(number = body.number.substringBefore('/').trim())
                        ).requiredBody()
                    ),
                    identity
                ).single()
            }
        } finally {
            catalog?.invalidateSnapshot()
        }
    }

    override suspend fun addItem(body: AddItemRequestDto): Response<PossessionDto> {
        val identity = server.currentIdentity()
        return coreV1Response {
            remember(listOf(remote.addItem(body).requiredBody()), identity).single()
        }
    }

    override suspend fun changeFinish(
        id: String,
        body: ChangeFinishRequestDto
    ): Response<PossessionDto> {
        val identity = server.currentIdentity()
        return coreV1Response {
            val item = remote.changeFinish(id, body).requiredBody()
            if (usesSimulation && item.id != id) {
                server.asUser(identity) { data -> data.possessions.removeAll { it.id == id } }
            }
            remember(listOf(item), identity).single()
        }
    }

    override suspend fun removeItem(id: String): Response<RemovedItemDto> {
        val identity = server.currentIdentity()
        return coreV1Response {
            val result = remote.removeItem(id).requiredBody()
            if (usesSimulation) {
                server.asUser(identity) { data -> data.possessions.removeAll { it.id == id } }
            }
            result
        }
    }

    /** Local debug overlays attach to real ids, and can never write inventory quantities to Core. */
    private suspend fun remember(
        items: List<PossessionDto>,
        identity: MockIdentity?,
        forMock: Boolean = false
    ): List<PossessionDto> {
        if (server.currentIdentity() != identity) {
            throw kotlinx.coroutines.CancellationException("Session changed")
        }
        if (!usesSimulation && !forMock) return items
        return server.asUser(identity, persist = false) { data ->
            val previousById = data.possessions.associateBy { it.id }
            val receivedIds = items.map { it.id }.toSet()
            data.possessions.removeAll { it.id in receivedIds }
            items.forEach { item ->
                val previous = previousById[item.id]
                data.remoteCards[item.card.id] = item.card
                data.possessions += StoredPossession(
                    item.id,
                    item.card.id,
                    item.finish,
                    item.quantity,
                    previous?.photo,
                    previous?.cover ?: false
                )
            }
            items.map { item ->
                val previous = previousById[item.id]
                if (pending is MockInventoryApi) {
                    item.copy(
                        photoUrl = previous?.photo?.let(MockPhotos::urlOf),
                        cover = previous?.cover ?: false
                    )
                } else {
                    item
                }
            }
        } ?: items
    }

    private companion object {
        const val PAGE_SIZE = 100
        const val PREVIEW_CARDS = 10
    }
}
