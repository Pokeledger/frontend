package ca.cstjean.pokeledger.data.inventory

import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.catalog.localCardErrors
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1LocalItem
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.ChangeFinishRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.CoreV1InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.LocalCardRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import ca.cstjean.pokeledger.data.inventory.remote.SetShelfDto
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.CollectionSummary
import ca.cstjean.pokeledger.domain.inventory.CreateCardResult
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityError
import ca.cstjean.pokeledger.domain.inventory.QuantityFilter
import ca.cstjean.pokeledger.domain.inventory.RemoveResult
import ca.cstjean.pokeledger.domain.inventory.SetShelf
import ca.cstjean.pokeledger.domain.inventory.ShelfSort
import ca.cstjean.pokeledger.domain.inventory.ShelvesResult
import ca.cstjean.pokeledger.domain.inventory.SummaryResult
import javax.inject.Inject
import retrofit2.Response

/** Maps the inventory contract to domain results. Works the same with the real and the simulated API. */
@Suppress("TooManyFunctions") // One function per route, plus the mapping of its errors.
class InventoryRepositoryImpl @Inject constructor(
    private val api: InventoryApi,
    private val caller: ApiCaller,
    private val changes: InventoryChanges
) : InventoryRepository {

    override val preparesLocalCards: Boolean get() = api is CoreV1InventoryApi

    override suspend fun addLocal(draft: LocalCardDraft, finish: Finish, quantity: Int): AddResult {
        val real = api as? CoreV1InventoryApi ?: return AddResult.Failed(RequestFailure.SERVER)
        val outcome = changing {
            real.addLocal(
                CoreV1LocalItem(
                    draft.name.trim(),
                    draft.collectorNumber.trim(),
                    draft.verificationSetId,
                    finish.apiValue,
                    quantity
                )
            )
        }
        return when (outcome) {
            is ApiOutcome.Success -> outcome.body.toDomain()?.let { AddResult.Success(it) }
                ?: AddResult.Failed(RequestFailure.SERVER)

            is ApiOutcome.Rejected -> outcome.error.toAddResult()

            is ApiOutcome.Failed -> AddResult.Failed(outcome.failure)
        }
    }

    override suspend fun list(page: Int, filter: InventoryFilter, pageSize: Int): InventoryResult =
        // Two different Pokédex numbers (the filter and the search) match nothing: no request is needed.
        if (filter.isContradictory) {
            InventoryResult.Success(PagedResult(emptyList(), page, 0))
        } else {
            listMatching(page, filter, pageSize)
        }

    private suspend fun listMatching(
        page: Int,
        filter: InventoryFilter,
        pageSize: Int
    ): InventoryResult = when (
        val outcome = caller.execute {
            api.listItems(
                page = page,
                pageSize = pageSize.coerceIn(1, MAX_PAGE_SIZE),
                name = filter.name,
                setId = filter.setId,
                rarity = filter.rarity,
                finish = filter.finish?.apiValue,
                cardId = filter.cardId,
                nationalPokedexNumber = filter.pokedexFilter,
                quantity = (filter.quantity as? QuantityFilter.Exactly)?.value,
                minQuantity = (filter.quantity as? QuantityFilter.AtLeast)?.value,
                sort = filter.sort.apiValue
            )
        }
    ) {
        is ApiOutcome.Success -> {
            val items = outcome.body.items.mapNotNull { it.toDomain() }
            InventoryResult.Success(PagedResult(items, outcome.body.page, outcome.body.total))
        }

        is ApiOutcome.Rejected -> InventoryResult.Failed(RequestFailure.SERVER)

        is ApiOutcome.Failed -> InventoryResult.Failed(outcome.failure)
    }

    override suspend fun summary(filter: InventoryFilter): SummaryResult =
        if (filter.isContradictory) {
            SummaryResult.Success(CollectionSummary(copies = 0, distinctCards = 0, duplicates = 0))
        } else {
            summaryMatching(filter)
        }

    private suspend fun summaryMatching(filter: InventoryFilter): SummaryResult = when (
        val outcome = caller.execute {
            api.summary(
                name = filter.name,
                setId = filter.setId,
                rarity = filter.rarity,
                finish = filter.finish?.apiValue,
                nationalPokedexNumber = filter.pokedexFilter,
                quantity = (filter.quantity as? QuantityFilter.Exactly)?.value,
                minQuantity = (filter.quantity as? QuantityFilter.AtLeast)?.value
            )
        }
    ) {
        is ApiOutcome.Success -> with(outcome.body) {
            SummaryResult.Success(CollectionSummary(copies, distinctCards, duplicates))
        }

        is ApiOutcome.Rejected -> SummaryResult.Failed(RequestFailure.SERVER)

        is ApiOutcome.Failed -> SummaryResult.Failed(outcome.failure)
    }

    override suspend fun sets(page: Int, filter: InventoryFilter): ShelvesResult =
        if (filter.isContradictory) {
            ShelvesResult.Success(PagedResult(emptyList(), page, 0))
        } else {
            setsMatching(page, filter)
        }

    private suspend fun setsMatching(page: Int, filter: InventoryFilter): ShelvesResult = when (
        val outcome = caller.execute {
            api.listSets(
                page = page,
                pageSize = PagedResult.PAGE_SIZE,
                name = filter.name,
                rarity = filter.rarity,
                finish = filter.finish?.apiValue,
                nationalPokedexNumber = filter.pokedexFilter,
                quantity = (filter.quantity as? QuantityFilter.Exactly)?.value,
                minQuantity = (filter.quantity as? QuantityFilter.AtLeast)?.value,
                sort = filter.shelfSort.takeIf { it != ShelfSort.NAME }?.apiValue
            )
        }
    ) {
        is ApiOutcome.Success -> {
            val shelves = outcome.body.items.map { it.toDomain() }
            ShelvesResult.Success(PagedResult(shelves, outcome.body.page, outcome.body.total))
        }

        is ApiOutcome.Rejected -> ShelvesResult.Failed(RequestFailure.SERVER)

        is ApiOutcome.Failed -> ShelvesResult.Failed(outcome.failure)
    }

    // A possession whose finish the app does not know is left out, like everywhere else.
    private fun SetShelfDto.toDomain() = SetShelf(
        key = setId ?: InventoryFilter.PERSONAL_SET,
        setName = setName,
        cardCount = cardCount,
        cards = OwnedCard.group(items.mapNotNull { it.toDomain() })
    )

    override suspend fun add(cardId: String, finish: Finish, quantity: Int): AddResult {
        val request = AddItemRequestDto(cardId, finish.apiValue, quantity)
        return when (val outcome = changing { api.addItem(request) }) {
            is ApiOutcome.Success ->
                outcome.body.toDomain()?.let { AddResult.Success(it) }
                    ?: AddResult.Failed(RequestFailure.SERVER)

            is ApiOutcome.Rejected -> outcome.error.toAddResult()

            is ApiOutcome.Failed -> AddResult.Failed(outcome.failure)
        }
    }

    override suspend fun createLocalCard(
        draft: LocalCardDraft,
        verificationId: String
    ): CreateCardResult {
        if (preparesLocalCards) {
            return CreateCardResult.Created(
                CatalogCardDto(
                    id = "pending-local-card",
                    name = draft.name.trim(),
                    number = draft.collectorNumber.trim(),
                    isLocal = true,
                    availableFinishes = Finish.entries.map { it.apiValue }
                ).toDomain()
            )
        }
        val request = LocalCardRequestDto(
            name = draft.name.trim(),
            collectorNumber = draft.collectorNumber.trim().ifEmpty { null },
            supertype = draft.category.apiValue,
            rarity = draft.rarity.trim().ifEmpty { null },
            verificationId = verificationId
        )
        return when (val outcome = caller.execute { api.createLocalCard(request) }) {
            is ApiOutcome.Success -> CreateCardResult.Created(outcome.body.toDomain())

            is ApiOutcome.Rejected -> when (outcome.error.code) {
                CODE_VERIFICATION_REQUIRED -> CreateCardResult.VerificationRequired

                else -> outcome.error.localCardErrors().takeIf { it.isNotEmpty() }
                    ?.let { CreateCardResult.Rejected(it) }
                    ?: CreateCardResult.Failed(RequestFailure.SERVER)
            }

            is ApiOutcome.Failed -> CreateCardResult.Failed(outcome.failure)
        }
    }

    override suspend fun changeFinish(possessionId: String, finish: Finish): ChangeFinishResult =
        patch(possessionId, ChangeFinishRequestDto(finish.apiValue))

    override suspend fun update(
        possessionId: String,
        finish: Finish,
        quantity: Int
    ): ChangeFinishResult = patch(possessionId, ChangeFinishRequestDto(finish.apiValue, quantity))

    private suspend fun patch(
        possessionId: String,
        request: ChangeFinishRequestDto
    ): ChangeFinishResult = when (
        val outcome = changing {
            api.changeFinish(possessionId, request)
        }
    ) {
        is ApiOutcome.Success ->
            outcome.body.toDomain()?.let { ChangeFinishResult.Success(it) }
                ?: ChangeFinishResult.Failed(RequestFailure.SERVER)

        is ApiOutcome.Rejected -> when {
            outcome.error.code == CODE_ITEM_NOT_FOUND -> ChangeFinishResult.NotFound

            outcome.error.code == CODE_QUANTITY_OVERFLOW -> ChangeFinishResult.QuantityOverflow

            outcome.error.hasFieldError("quantity") ->
                ChangeFinishResult.InvalidQuantity(outcome.error.quantityError())

            outcome.error.hasFieldError("finish") -> ChangeFinishResult.FinishNotAvailable

            else -> ChangeFinishResult.Failed(RequestFailure.SERVER)
        }

        is ApiOutcome.Failed -> ChangeFinishResult.Failed(outcome.failure)
    }

    override suspend fun remove(possessionId: String): RemoveResult =
        when (val outcome = changing { api.removeItem(possessionId) }) {
            is ApiOutcome.Success -> if (outcome.body.id == possessionId) {
                RemoveResult.Success
            } else {
                RemoveResult.Failed(RequestFailure.SERVER)
            }

            is ApiOutcome.Rejected -> if (outcome.error.code == CODE_ITEM_NOT_FOUND) {
                RemoveResult.NotFound
            } else {
                RemoveResult.Failed(RequestFailure.SERVER)
            }

            is ApiOutcome.Failed -> RemoveResult.Failed(outcome.failure)
        }

    // A change was asked: whatever the answer, the lists read before it may be stale.
    private suspend fun <T> changing(call: suspend () -> Response<T>): ApiOutcome<T> = try {
        caller.execute(call)
    } finally {
        changes.changed()
    }

    private fun ApiErrorDto.toAddResult(): AddResult = when {
        code == CODE_CARD_NOT_FOUND -> AddResult.CardNotFound
        code == CODE_QUANTITY_OVERFLOW -> AddResult.QuantityOverflow
        hasFieldError("quantity") -> AddResult.InvalidQuantity(quantityError())
        hasFieldError("finish") -> AddResult.FinishNotAvailable
        hasFieldError("cardId") -> AddResult.CardNotFound
        else -> AddResult.Failed(RequestFailure.SERVER)
    }

    // A possession whose finish the app does not know cannot be shown: it is left out.
    private fun PossessionDto.toDomain(): Possession? = Finish.fromApi(finish)?.let {
        Possession(
            id = id,
            card = card.toDomain(),
            finish = it,
            quantity = quantity,
            duplicates = duplicates,
            photoUrl = photoUrlOf(photoUrl),
            isCover = cover
        )
    }

    private companion object {
        /** Largest `pageSize` of the contract. */
        const val MAX_PAGE_SIZE = 50
        const val CODE_CARD_NOT_FOUND = "CARD_NOT_FOUND"
        const val CODE_ITEM_NOT_FOUND = "ITEM_NOT_FOUND"
        const val CODE_QUANTITY_OVERFLOW = "QUANTITY_OVERFLOW"
        const val CODE_VERIFICATION_REQUIRED = "VERIFICATION_REQUIRED"
    }
}

private fun ApiErrorDto.hasFieldError(field: String) = errors.any { it.field == field }

private fun ApiErrorDto.quantityError(): QuantityError {
    val code = errors.first { it.field == "quantity" }.code
    return QuantityError.entries.firstOrNull { it.name == code } ?: QuantityError.NOT_POSITIVE
}
