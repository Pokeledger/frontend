package ca.cstjean.pokeledger.data.inventory.mock

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.ChangeFinishRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.LocalCardRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import ca.cstjean.pokeledger.data.inventory.remote.PossessionPageDto
import ca.cstjean.pokeledger.data.inventory.remote.RemovedItemDto
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardRules
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import retrofit2.Response

/**
 * Simulated inventory, enabled by `pokeledger.mock.inventory=true` (debug builds only). It keeps the
 * possessions in memory, lost when the app closes, and applies the rules of docs/api/inventory.md:
 * additions accumulate per card and finish, a changed finish merges into an existing possession,
 * invalid requests change nothing. Scenario cards are listed in [MockCatalogData]. Delete this
 * package once the real service is deployed.
 */
@Suppress("TooManyFunctions") // Atomic mutations share one in-memory store.
class MockInventoryApi(private val json: Json, private val latencyMillis: Long) : InventoryApi {
    private val responses = MockResponses(json)
    private val lock = Mutex()
    private val possessions = mutableListOf<PossessionDto>()
    private val localCards = mutableMapOf<String, CatalogCardDto>()

    @Inject
    constructor(json: Json) : this(json, DEFAULT_LATENCY_MILLIS)

    override suspend fun listItems(page: Int, pageSize: Int): Response<PossessionPageDto> {
        delay(latencyMillis)
        return lock.withLock {
            val sorted = possessions.sortedWith(compareBy({ it.card.name }, { it.finish }))
            val size = pageSize.coerceIn(1, MAX_PAGE_SIZE)
            val items = sorted.drop((page - 1).coerceAtLeast(0) * size).take(size)
            Response.success(PossessionPageDto(items, page, size, sorted.size))
        }
    }

    override suspend fun addItem(body: AddItemRequestDto): Response<PossessionDto> {
        delay(latencyMillis)
        scenarioFailure(body.cardId)?.let { return it }
        return lock.withLock { add(body) }
    }

    private fun add(body: AddItemRequestDto): Response<PossessionDto> {
        val card = (MockCatalogData.find(body.cardId) ?: localCards[body.cardId])
            ?: return responses.error(MockResponses.HTTP_NOT_FOUND, "CARD_NOT_FOUND")
        val finish = Finish.fromApi(body.finish)
        return when {
            body.quantity <= 0 -> responses.invalid("quantity", "NOT_POSITIVE")
            finish == null -> responses.invalid("finish", "INVALID")
            body.finish !in card.availableFinishes -> responses.invalid("finish", "NOT_AVAILABLE")
            else -> accumulate(card, finish, body.quantity)
        }
    }

    // Same card and finish: the quantities add up, atomically (the lock is held by the caller).
    private fun accumulate(
        card: CatalogCardDto,
        finish: Finish,
        quantity: Int
    ): Response<PossessionDto> {
        val index = possessions.indexOfFirst {
            it.card.id == card.id && it.finish == finish.apiValue
        }
        return if (index < 0) {
            val created =
                PossessionDto(UUID.randomUUID().toString(), card, finish.apiValue, quantity)
            possessions += created
            Response.success(HTTP_CREATED, created)
        } else {
            addTo(index, quantity)
        }
    }

    // Adds copies to an existing possession, refusing a total beyond the largest quantity.
    private fun addTo(index: Int, extra: Int): Response<PossessionDto> {
        val total = possessions[index].quantity.toLong() + extra
        if (total > Int.MAX_VALUE) {
            return responses.error(MockResponses.HTTP_CONFLICT, "QUANTITY_OVERFLOW")
        }
        val updated = possessions[index].copy(quantity = total.toInt())
        possessions[index] = updated
        return Response.success(updated)
    }

    override suspend fun createLocalCard(body: LocalCardRequestDto): Response<CatalogCardDto> {
        delay(latencyMillis)
        val name = body.name.trim()
        val category = CardCategory.fromApi(body.category)
        return when {
            name.isEmpty() -> responses.invalid("name", "REQUIRED")

            name.length > LocalCardRules.NAME_MAX -> responses.invalid("name", "TOO_LONG")

            category == null -> responses.invalid("category", "INVALID")

            (body.collectorNumber?.trim()?.length ?: 0) > LocalCardRules.COLLECTOR_NUMBER_MAX ->
                responses.invalid("collectorNumber", "TOO_LONG")

            (body.rarity?.trim()?.length ?: 0) > LocalCardRules.RARITY_MAX ->
                responses.invalid("rarity", "TOO_LONG")

            body.verificationId != MockCatalogData.verificationIdFor(name) ->
                responses.error(MockResponses.HTTP_CONFLICT, "VERIFICATION_REQUIRED")

            else -> lock.withLock {
                val card = CatalogCardDto(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    collectorNumber = body.collectorNumber?.trim()?.ifEmpty { null },
                    setName = null,
                    category = category.apiValue,
                    rarity = body.rarity?.trim()?.ifEmpty { null },
                    availableFinishes = Finish.entries.map { it.apiValue },
                    isLocal = true
                )
                localCards[card.id] = card
                Response.success(HTTP_CREATED, card)
            }
        }
    }

    override suspend fun changeFinish(
        id: String,
        body: ChangeFinishRequestDto
    ): Response<PossessionDto> {
        delay(latencyMillis)
        return lock.withLock {
            mutationFailure<PossessionDto>(id) ?: change(id, body)
        }
    }

    private fun change(id: String, body: ChangeFinishRequestDto): Response<PossessionDto> {
        val index = possessions.indexOfFirst { it.id == id }
        if (index < 0) return responses.error(MockResponses.HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
        val current = possessions[index]
        val target = body.finish
        val finish = Finish.fromApi(target)
        val quantity = body.quantity ?: current.quantity
        return when {
            quantity <= 0 -> responses.invalid("quantity", "NOT_POSITIVE")

            finish == null -> responses.invalid("finish", "INVALID")

            target !in current.card.availableFinishes -> responses.invalid(
                "finish",
                "NOT_AVAILABLE"
            )

            target == current.finish -> {
                val updated = current.copy(quantity = quantity)
                possessions[index] = updated
                Response.success(updated)
            }

            else -> move(index, finish, quantity)
        }
    }

    // RM-INV-08 is still to be written by the backend: the proposal is to add the quantities.
    private fun move(index: Int, finish: Finish, quantity: Int): Response<PossessionDto> {
        val current = possessions[index]
        val other = possessions.indexOfFirst {
            it.card.id == current.card.id && it.finish == finish.apiValue
        }
        return if (other < 0) {
            val moved = current.copy(finish = finish.apiValue, quantity = quantity)
            possessions[index] = moved
            Response.success(moved)
        } else {
            // Merge into the possession already held; the moved one disappears if it worked.
            addTo(other, quantity).also { if (it.isSuccessful) possessions.removeAt(index) }
        }
    }

    override suspend fun removeItem(id: String): Response<RemovedItemDto> {
        delay(latencyMillis)
        return lock.withLock {
            mutationFailure<RemovedItemDto>(id)?.let { return@withLock it }
            if (!possessions.removeAll { it.id == id }) {
                responses.error(MockResponses.HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
            } else {
                Response.success(RemovedItemDto(id))
            }
        }
    }

    private fun <T> mutationFailure(id: String): Response<T>? {
        val current = possessions.find { it.id == id } ?: return null
        return when (current.card.name.lowercase()) {
            "inventory-offline" -> throw IOException("Simulated inventory failure")

            "inventory-servererror" ->
                responses.error(MockResponses.HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")

            "inventory-missing" -> {
                // Simulates a removal on another phone before this request reaches the server.
                possessions.remove(current)
                responses.error(MockResponses.HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
            }

            else -> null
        }
    }

    private fun scenarioFailure(cardId: String): Response<PossessionDto>? = when (cardId) {
        MockCatalogData.CARD_OFFLINE -> throw IOException("Simulated failure")

        MockCatalogData.CARD_SERVER_ERROR ->
            responses.error(MockResponses.HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")

        MockCatalogData.CARD_TOO_MANY_REQUESTS ->
            responses.error(MockResponses.HTTP_TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS")

        MockCatalogData.CARD_UNAUTHORIZED ->
            responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")

        else -> null
    }

    private companion object {
        const val DEFAULT_LATENCY_MILLIS = 600L
        const val HTTP_CREATED = 201
        const val MAX_PAGE_SIZE = 50
    }
}
