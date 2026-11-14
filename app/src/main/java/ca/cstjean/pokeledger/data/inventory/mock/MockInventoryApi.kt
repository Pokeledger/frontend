package ca.cstjean.pokeledger.data.inventory.mock

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.catalog.remote.CardCriteriaDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.common.mock.MockResponses
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockUserData
import ca.cstjean.pokeledger.data.common.mock.StoredPossession
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.ChangeFinishRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.CollectionSummaryDto
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.LocalItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import ca.cstjean.pokeledger.data.inventory.remote.PossessionPageDto
import ca.cstjean.pokeledger.data.inventory.remote.RemovedItemDto
import ca.cstjean.pokeledger.data.inventory.remote.SetShelfDto
import ca.cstjean.pokeledger.data.inventory.remote.SetShelfPageDto
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardRules
import ca.cstjean.pokeledger.domain.history.MovementKind
import ca.cstjean.pokeledger.domain.inventory.PhotoRules
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import okhttp3.Headers.Companion.headersOf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import retrofit2.Response

/**
 * Simulated inventory, enabled by `pokeledger.mock.inventory=true` (debug builds only). The possessions
 * belong to the signed-in account and are kept by [MockServer], so they survive a restart. It applies the
 * rules of docs/api/inventory.md: additions accumulate per card and finish, a changed finish merges into
 * an existing possession, doubles are counted per card and finish, invalid requests change nothing, no
 * session answers `401`. Scenario cards, and the scenario names that make the list fail (`offline`,
 * `servererror`, `toomany`, `unauthorized`), are in [MockCatalogData]. An account without possessions
 * (the admin) shows the empty collection. Delete this package once the real service is deployed.
 */
@Suppress("TooManyFunctions") // One simulated service: a function per route and per rule.
class MockInventoryApi(
    json: Json,
    private val server: MockServer,
    private val latencyMillis: Long,
    private val photos: MockPhotoFiles = InMemoryMockPhotoFiles()
) : InventoryApi {
    private val responses = MockResponses(json)

    @Inject
    constructor(json: Json, server: MockServer, photos: MockPhotoFiles) :
        this(json, server, DEFAULT_LATENCY_MILLIS, photos)

    override suspend fun exportInventory(): Response<ResponseBody> {
        delay(latencyMillis)
        return server.asUser { data ->
            val csv = inventoryCsv(data.possessions) { data.cardOf(it) }
            Response.success(
                csv.toResponseBody("text/csv; charset=utf-8".toMediaType()),
                headersOf("Content-Disposition", "attachment; filename=pokeledger-inventory.csv")
            )
        } ?: unauthorized()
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
        delay(latencyMillis)
        val criteria = MockInventoryCriteria(
            name, setId, rarity, finish, cardId, nationalPokedexNumber, quantity, minQuantity, sort
        )
        val refused = listFailure<PossessionPageDto>(criteria)
            ?: when {
                page < 1 -> responses.invalidQuery("page")
                pageSize !in 1..MAX_PAGE_SIZE -> responses.invalidQuery("pageSize")
                else -> null
            }
        return refused ?: server.asUser { data ->
            val sorted = data.possessionDtos()
                .filter(criteria::matches)
                .sortedWith(criteria.order(data.ownedByCard()))
            val size = pageSize.coerceIn(1, MAX_PAGE_SIZE)
            val offset = (page.toLong() - 1) * size
            val items = if (offset >= sorted.size) {
                emptyList()
            } else {
                sorted.drop(offset.toInt()).take(size)
            }
            Response.success(PossessionPageDto(items, page, size, sorted.size))
        } ?: unauthorized()
    }

    // « Par extension »: a page of extensions, each with the possessions of its first cards (by number).
    @Suppress("LongParameterList") // One parameter per filter of the route.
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
    ): Response<SetShelfPageDto> {
        delay(latencyMillis)
        val criteria = MockInventoryCriteria(
            name = name,
            rarity = rarity,
            finish = finish,
            pokedexNumber = nationalPokedexNumber,
            quantity = quantity,
            minQuantity = minQuantity
        )
        val refused = listFailure<SetShelfPageDto>(criteria) ?: when {
            page < 1 -> responses.invalidQuery("page")
            pageSize !in 1..MAX_PAGE_SIZE -> responses.invalidQuery("pageSize")
            sort != null && sort !in SHELF_SORTS -> responses.invalidQuery("sort")
            else -> null
        }
        return refused ?: server.asUser { data ->
            val shelves = data.possessionDtos()
                .filter(criteria::matches)
                .groupBy { it.card.setId }
                .map { (setId, possessions) -> shelfOf(setId, possessions) }
                .sortedWith(shelfOrder(sort))
            val size = pageSize.coerceIn(1, MAX_PAGE_SIZE)
            val offset = (page.toLong() - 1) * size
            val items = if (offset >= shelves.size) {
                emptyList()
            } else {
                shelves.drop(offset.toInt()).take(size)
            }
            Response.success(SetShelfPageDto(items, page, size, shelves.size))
        } ?: unauthorized()
    }

    // By name (the personal cards last); or by the number of cards owned of the extension, then by name.
    private fun shelfOrder(sort: String?): Comparator<SetShelfDto> {
        val byName = compareBy<SetShelfDto>({ it.setId == null }, { it.setName?.lowercase() })
        return when (sort) {
            "cards" -> compareByDescending<SetShelfDto> { it.cardCount }.then(byName)
            "cards_asc" -> compareBy<SetShelfDto> { it.cardCount }.then(byName)
            else -> byName
        }
    }

    private fun shelfOf(setId: String?, possessions: List<PossessionDto>): SetShelfDto {
        val byNumber =
            compareBy<PossessionDto>({
                numberOf(it.card)
            }, { it.card.name.lowercase() }, { it.card.id })
        val cards = possessions.sortedWith(
            byNumber.thenBy {
                Finish.fromApi(it.finish)?.ordinal ?: Int.MAX_VALUE
            }
        ).groupBy { it.card.id }.values.toList()
        return SetShelfDto(
            setId = setId,
            setName = possessions.first().card.setName,
            cardCount = cards.size,
            items = cards.take(PREVIEW_CARDS).flatten()
        )
    }

    override suspend fun summary(
        name: String?,
        setId: String?,
        rarity: String?,
        finish: String?,
        nationalPokedexNumber: Int?,
        quantity: Int?,
        minQuantity: Int?
    ): Response<CollectionSummaryDto> {
        delay(latencyMillis)
        val criteria = MockInventoryCriteria(
            name = name,
            setId = setId,
            rarity = rarity,
            finish = finish,
            pokedexNumber = nationalPokedexNumber,
            quantity = quantity,
            minQuantity = minQuantity
        )
        listFailure<CollectionSummaryDto>(criteria)?.let { return it }
        return server.asUser { data ->
            val matching = data.possessionDtos().filter(criteria::matches)
            Response.success(
                CollectionSummaryDto(
                    copies = matching.sumOf { it.quantity.toLong() },
                    distinctCards = matching.distinctBy { it.card.id }.size,
                    duplicates = matching.sumOf { it.duplicates.toLong() }
                )
            )
        } ?: unauthorized()
    }

    // No session first (as the real server), then an invalid criterion, then the failures of the
    // scenario names (`offline`, `servererror`…).
    private suspend fun <T> listFailure(criteria: MockInventoryCriteria): Response<T>? {
        val invalid = criteria.invalidField()
        return when {
            server.asUser { true } == null -> unauthorized()
            invalid != null -> responses.invalid(invalid.first, invalid.second)
            else -> scenarioListFailure(criteria.name)
        }
    }

    private fun <T> scenarioListFailure(name: String?): Response<T>? =
        when (name?.trim()?.lowercase()) {
            MockCatalogData.OFFLINE -> throw IOException("Simulated failure")

            MockCatalogData.SERVER_ERROR ->
                responses.error(MockResponses.HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")

            MockCatalogData.TOO_MANY_REQUESTS ->
                responses.error(MockResponses.HTTP_TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS")

            MockCatalogData.UNAUTHORIZED -> unauthorized()

            else -> null
        }

    override suspend fun addItem(body: AddItemRequestDto): Response<PossessionDto> {
        delay(latencyMillis)
        scenarioFailure(body.cardId)?.let { return it }
        return server.asUser { data -> data.add(body) } ?: unauthorized()
    }

    private fun MockUserData.add(body: AddItemRequestDto): Response<PossessionDto> {
        val card = cardOf(body.cardId)
            ?: return responses.error(MockResponses.HTTP_NOT_FOUND, "CARD_NOT_FOUND")
        val finish = Finish.fromApi(body.finish)
        return when {
            body.quantity <= 0 -> responses.invalid("quantity", "NOT_POSITIVE")
            finish == null -> responses.invalid("finish", "INVALID")
            body.finish !in card.availableFinishes -> responses.invalid("finish", "NOT_AVAILABLE")
            else -> accumulate(card, finish, body.quantity)
        }
    }

    // Same card and finish: the quantities add up, atomically (the server lock is held).
    private fun MockUserData.accumulate(
        card: CatalogCardDto,
        finish: Finish,
        quantity: Int
    ): Response<PossessionDto> {
        val index = possessions.indexOfFirst {
            it.cardId == card.id && it.finish == finish.apiValue
        }
        return if (index < 0) {
            val created =
                StoredPossession(UUID.randomUUID().toString(), card.id, finish.apiValue, quantity)
            possessions += created
            record(ACQUISITION, card.id, finish.apiValue, quantity)
            Response.success(HTTP_CREATED, dtoOf(created, card))
        } else {
            addTo(index, quantity, card).also {
                if (it.isSuccessful) record(ACQUISITION, card.id, finish.apiValue, quantity)
            }
        }
    }

    // Adds copies to an existing possession, refusing a total beyond the largest quantity.
    private fun MockUserData.addTo(
        index: Int,
        extra: Int,
        card: CatalogCardDto
    ): Response<PossessionDto> {
        val total = possessions[index].quantity.toLong() + extra
        if (total > Int.MAX_VALUE) {
            return responses.error(MockResponses.HTTP_CONFLICT, "QUANTITY_OVERFLOW")
        }
        val updated = possessions[index].copy(quantity = total.toInt())
        possessions[index] = updated
        return Response.success(dtoOf(updated, card))
    }

    /**
     * A3.7 like Core main: the personal card and its possession at once, after checking again that the catalog
     * does not know the card (extension, name, number). The extension only serves the check: it is not kept on the
     * personal card. Nothing is created when any check fails.
     */
    override suspend fun addLocal(body: LocalItemRequestDto): Response<PossessionDto> {
        delay(latencyMillis)
        val name = body.name.trim()
        val number = body.number.substringBefore('/').trim()
        val criteria = CardCriteriaDto(body.setId, name, number)
        val finish = Finish.fromApi(body.finish)
        return when {
            name.isEmpty() -> responses.invalid("name", "REQUIRED")

            name.length > LocalCardRules.NAME_MAX -> responses.invalid("name", "TOO_LONG")

            number.isEmpty() -> responses.invalid("number", "REQUIRED")

            number.length > LocalCardRules.COLLECTOR_NUMBER_MAX -> responses.invalid(
                "number",
                "TOO_LONG"
            )

            MockCatalogData.sets.none {
                it.id == body.setId
            } -> responses.invalid("setId", "NOT_FOUND")

            finish == null -> responses.invalid("finish", "INVALID")

            body.quantity <= 0 -> responses.invalid("quantity", "NOT_POSITIVE")

            name.equals(MockCatalogData.UNAVAILABLE_NAME, ignoreCase = true) ->
                responses.error(HTTP_UNAVAILABLE, "CATALOG_UNAVAILABLE")

            MockCatalogData.find(criteria) != null ->
                responses.error(MockResponses.HTTP_CONFLICT, "CARD_IN_CATALOG")

            else -> server.asUser { data ->
                val card = CatalogCardDto(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    number = number,
                    availableFinishes = Finish.entries.map { it.apiValue },
                    isLocal = true
                )
                data.localCards += card
                data.accumulate(card, finish, body.quantity)
            } ?: unauthorized()
        }
    }

    override suspend fun changeFinish(
        id: String,
        body: ChangeFinishRequestDto
    ): Response<PossessionDto> {
        delay(latencyMillis)
        return server.asUser { data ->
            data.mutationFailure<PossessionDto>(id) ?: data.change(id, body)
        } ?: unauthorized()
    }

    private fun MockUserData.change(
        id: String,
        body: ChangeFinishRequestDto
    ): Response<PossessionDto> {
        val index = possessions.indexOfFirst { it.id == id }
        val current = possessions.getOrNull(index)
        val card = current?.let { cardOf(it.cardId) }
        val target = body.finish
        val finish = Finish.fromApi(target)
        val quantity = body.quantity ?: current?.quantity
        return when {
            current == null || card == null ->
                responses.error(MockResponses.HTTP_NOT_FOUND, "ITEM_NOT_FOUND")

            quantity == null || quantity <= 0 -> responses.invalid("quantity", "NOT_POSITIVE")

            finish == null -> responses.invalid("finish", "INVALID")

            target !in card.availableFinishes -> responses.invalid("finish", "NOT_AVAILABLE")

            target == current.finish -> {
                val updated = current.copy(quantity = quantity)
                possessions[index] = updated
                // An unchanged quantity is not a correction: nothing happened, so no event (RM-HIS-01).
                if (quantity != current.quantity) {
                    record(CORRECTION, card.id, current.finish, quantity - current.quantity)
                }
                Response.success(dtoOf(updated, card))
            }

            else -> move(index, finish, card, quantity)
        }
    }

    // RM-INV-08 is still to be written by the backend: the proposal is to add the quantities.
    private fun MockUserData.move(
        index: Int,
        finish: Finish,
        card: CatalogCardDto,
        quantity: Int
    ): Response<PossessionDto> {
        val current = possessions[index]
        val other = possessions.indexOfFirst {
            it.cardId == current.cardId && it.finish == finish.apiValue
        }
        return if (other < 0) {
            val moved = current.copy(finish = finish.apiValue, quantity = quantity)
            possessions[index] = moved
            recordFinishChange(current, finish.apiValue, quantity)
            Response.success(dtoOf(moved, card))
        } else {
            // Merge into the possession already held; the moved one disappears if it worked, and
            // its places in binders move to the one kept.
            val keptId = possessions[other].id
            addTo(other, quantity, card).also {
                if (it.isSuccessful) {
                    recordFinishChange(current, finish.apiValue, quantity)
                    possessions.removeAt(index)
                    current.photo?.let(photos::delete)
                    // The copy shown in the inventory stays shown: the one kept takes its place.
                    if (current.cover) {
                        val kept = possessions.indexOfFirst { it.id == keptId }
                        possessions[kept] = possessions[kept].copy(cover = true)
                    }
                    foldPossession(current.id, keptId)
                }
            }
        }
    }

    // A change of finish is one correction: the copies that moved to [finish], then the difference when the
    // quantity was edited at the same time, so the stock of each finish can be rebuilt from the events.
    private fun MockUserData.recordFinishChange(
        from: StoredPossession,
        finish: String,
        quantity: Int
    ) {
        record(CORRECTION, from.cardId, finish, from.quantity, previousFinish = from.finish)
        if (quantity != from.quantity) {
            record(CORRECTION, from.cardId, finish, quantity - from.quantity)
        }
    }

    override suspend fun removeItem(id: String): Response<RemovedItemDto> {
        delay(latencyMillis)
        return server.asUser { data ->
            data.mutationFailure<RemovedItemDto>(id)?.let { return@asUser it }
            // Its places in binders go with it (RM-INV-09), and its photo.
            val removed = data.possessions.firstOrNull { it.id == id }
            val photo = removed?.photo
            if (data.removePossession(id)) {
                removed?.let { data.record(REMOVAL, it.cardId, it.finish, -it.quantity) }
                photo?.let(photos::delete)
                Response.success(RemovedItemDto(id))
            } else {
                responses.error(MockResponses.HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
            }
        } ?: unauthorized()
    }

    // The photo of a copy (proposed contract, backend P2A26E1-148): kept in [photos], its URL answered by
    // MockPhotoInterceptor. Same rules as the real server: JPEG, PNG or WebP, 5 MiB at most.
    override suspend fun uploadPhoto(
        id: String,
        image: MultipartBody.Part
    ): Response<PossessionDto> {
        delay(latencyMillis)
        val type = image.body.contentType()?.let { "${it.type}/${it.subtype}" }
        val bytes = Buffer().also { image.body.writeTo(it) }.readByteArray()
        return server.asUser { data ->
            data.mutationFailure<PossessionDto>(id) ?: data.setPhoto(id, type, bytes)
        } ?: unauthorized()
    }

    private fun MockUserData.setPhoto(
        id: String,
        type: String?,
        bytes: ByteArray
    ): Response<PossessionDto> {
        val index = possessions.indexOfFirst { it.id == id }
        val current = possessions.getOrNull(index)
        val card = current?.let { cardOf(it.cardId) }
        return when {
            current == null || card == null ->
                responses.error(MockResponses.HTTP_NOT_FOUND, "ITEM_NOT_FOUND")

            type == null || type !in PhotoRules.TYPES ->
                responses.error(HTTP_UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE")

            bytes.size > PhotoRules.MAX_BYTES ->
                responses.error(HTTP_PAYLOAD_TOO_LARGE, "PHOTO_TOO_LARGE")

            else -> {
                // A new name for each photo: the image loader never shows the previous one from its cache.
                val name = "${UUID.randomUUID()}.${MockPhotos.extensionOf(type)}"
                photos.save(name, bytes)
                current.photo?.let(photos::delete)
                val updated = current.copy(photo = name)
                possessions[index] = updated
                Response.success(dtoOf(updated, card))
            }
        }
    }

    override suspend fun removePhoto(id: String): Response<PossessionDto> {
        delay(latencyMillis)
        return server.asUser { data ->
            data.mutationFailure<PossessionDto>(id) ?: data.clearPhoto(id)
        } ?: unauthorized()
    }

    private fun MockUserData.clearPhoto(id: String): Response<PossessionDto> {
        val index = possessions.indexOfFirst { it.id == id }
        val current = possessions.getOrNull(index)
        val card = current?.let { cardOf(it.cardId) }
            ?: return responses.error(MockResponses.HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
        current.photo?.let(photos::delete)
        val updated = current.copy(photo = null)
        possessions[index] = updated
        return Response.success(dtoOf(updated, card))
    }

    // One copy per card is shown in the inventory: choosing one clears the others of the same card.
    override suspend fun setCover(id: String): Response<PossessionDto> {
        delay(latencyMillis)
        return server.asUser { data ->
            data.mutationFailure<PossessionDto>(id) ?: data.cover(id)
        } ?: unauthorized()
    }

    private fun MockUserData.cover(id: String): Response<PossessionDto> {
        val chosen = possessions.firstOrNull { it.id == id }
        val card = chosen?.let { cardOf(it.cardId) }
            ?: return responses.error(MockResponses.HTTP_NOT_FOUND, "ITEM_NOT_FOUND")
        possessions.replaceAll {
            if (it.cardId == chosen.cardId) it.copy(cover = it.id == id) else it
        }
        return Response.success(dtoOf(possessions.first { it.id == id }, card))
    }

    private fun <T> MockUserData.mutationFailure(id: String): Response<T>? {
        val current = possessions.find { it.id == id } ?: return null
        return when (cardOf(current.cardId)?.name?.lowercase()) {
            "inventory-offline" -> throw IOException("Simulated inventory failure")

            "inventory-servererror" ->
                responses.error(MockResponses.HTTP_INTERNAL_ERROR, "INTERNAL_ERROR")

            "inventory-missing" -> {
                // Another phone removed the possession before the request reached the server.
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

        MockCatalogData.CARD_UNAUTHORIZED -> unauthorized()

        else -> null
    }

    private fun <T> unauthorized(): Response<T> =
        responses.error(MockResponses.HTTP_UNAUTHORIZED, "UNAUTHORIZED")

    companion object {
        private const val DEFAULT_LATENCY_MILLIS = 450L

        /** How many cards of an extension its row shows (the extension screen has them all). */
        private const val PREVIEW_CARDS = 10

        private fun numberOf(card: CatalogCardDto): Int =
            card.number?.takeWhile { it.isDigit() }?.toIntOrNull() ?: Int.MAX_VALUE

        // The kinds of event this service writes in the history (docs/api/history.md).
        private val ACQUISITION = MovementKind.ACQUISITION.apiValue
        private val CORRECTION = MovementKind.CORRECTION.apiValue
        private val REMOVAL = MovementKind.REMOVAL.apiValue

        private const val HTTP_CREATED = 201
        private const val HTTP_UNAVAILABLE = 503
        private const val HTTP_PAYLOAD_TOO_LARGE = 413
        private const val HTTP_UNSUPPORTED_MEDIA_TYPE = 415
        private val SHELF_SORTS = setOf("name", "cards", "cards_asc")

        // C0: pageSize at most 100.
        private const val MAX_PAGE_SIZE = 100

        /** A card of the catalog, or a personal card of this account. */
        fun MockUserData.cardOf(id: String): CatalogCardDto? =
            remoteCards[id] ?: localCards.firstOrNull { it.id == id }
                ?: MockCatalogData.find(id).takeUnless { remoteCatalog }

        /** Doubles per card **and** finish (Q7): every copy beyond the first one. */
        fun duplicatesOf(quantity: Int): Int = (quantity - 1).coerceAtLeast(0)

        private fun dtoOf(stored: StoredPossession, card: CatalogCardDto): PossessionDto =
            PossessionDto(
                stored.id,
                card,
                stored.finish,
                stored.quantity,
                duplicatesOf(stored.quantity),
                stored.photo?.let(MockPhotos::urlOf),
                stored.cover
            )

        /** The possessions whose card is still known, as the API shows them. */
        fun MockUserData.possessionDtos(): List<PossessionDto> = possessions.mapNotNull { stored ->
            cardOf(stored.cardId)?.let { dtoOf(stored, it) }
        }

        /** Copies of each card, in every finish (RM-GOL-05: read, never reserved). */
        fun MockUserData.ownedByCard(): Map<String, Int> = possessions
            .groupBy { it.cardId }
            .mapValues { (_, same) ->
                same.sumOf { it.quantity.toLong() }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            }
    }
}
