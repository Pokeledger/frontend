package ca.cstjean.pokeledger.data.binders

import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.binders.remote.AddBinderItemDto
import ca.cstjean.pokeledger.data.binders.remote.BinderDto
import ca.cstjean.pokeledger.data.binders.remote.BinderEntryDto
import ca.cstjean.pokeledger.data.binders.remote.BinderOrderRequestDto
import ca.cstjean.pokeledger.data.binders.remote.BinderSummaryDto
import ca.cstjean.pokeledger.data.binders.remote.BindersApi
import ca.cstjean.pokeledger.data.binders.remote.CreateBinderDto
import ca.cstjean.pokeledger.data.binders.remote.UpdateBinderDto
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.ApiOutcome
import ca.cstjean.pokeledger.data.inventory.toDomain
import ca.cstjean.pokeledger.domain.binders.AddToBinderResult
import ca.cstjean.pokeledger.domain.binders.Binder
import ca.cstjean.pokeledger.domain.binders.BinderEntry
import ca.cstjean.pokeledger.domain.binders.BinderNameError
import ca.cstjean.pokeledger.domain.binders.BinderRepository
import ca.cstjean.pokeledger.domain.binders.BinderResult
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.domain.binders.BinderSummary
import ca.cstjean.pokeledger.domain.binders.BindersResult
import ca.cstjean.pokeledger.domain.binders.DeleteBinderResult
import ca.cstjean.pokeledger.domain.binders.LineageCoverage
import ca.cstjean.pokeledger.domain.binders.RemoveFromBinderResult
import ca.cstjean.pokeledger.domain.binders.ReorderResult
import ca.cstjean.pokeledger.domain.binders.SaveBinderResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import javax.inject.Inject

/** Maps the binders contract to domain results. Works the same with the real and the simulated API. */
@Suppress("TooManyFunctions") // One function per route of the contract, plus their mappings.
class BinderRepositoryImpl @Inject constructor(
    private val api: BindersApi,
    private val caller: ApiCaller
) : BinderRepository {

    override suspend fun list(cardId: String?, name: String?): BindersResult = when (
        val outcome = caller.execute { api.listBinders(cardId, name?.trim()?.ifEmpty { null }) }
    ) {
        is ApiOutcome.Success ->
            BindersResult.Success(outcome.body.items.map { it.toDomain() })

        is ApiOutcome.Rejected -> BindersResult.Failed(RequestFailure.SERVER)

        is ApiOutcome.Failed -> BindersResult.Failed(outcome.failure)
    }

    override suspend fun get(id: String, sort: BinderSort): BinderResult =
        when (val outcome = caller.execute { api.getBinder(id, sort.apiValue) }) {
            is ApiOutcome.Success -> BinderResult.Success(outcome.body.toDomain())

            is ApiOutcome.Rejected ->
                if (outcome.error.code in setOf(CODE_BINDER_NOT_FOUND, "NOT_FOUND")) {
                    BinderResult.NotFound
                } else {
                    BinderResult.Failed(RequestFailure.SERVER)
                }

            is ApiOutcome.Failed -> BinderResult.Failed(outcome.failure)
        }

    override suspend fun create(name: String, color: String?): SaveBinderResult =
        saved(caller.execute { api.createBinder(CreateBinderDto(name.trim(), color)) })

    override suspend fun update(
        binder: BinderSummary,
        name: String,
        color: String?
    ): SaveBinderResult = saved(
        caller.execute {
            api.updateBinder(binder.id, UpdateBinderDto(name.trim(), color, binder.revision))
        }
    )

    private fun saved(outcome: ApiOutcome<BinderSummaryDto>): SaveBinderResult = when (outcome) {
        is ApiOutcome.Success -> SaveBinderResult.Saved(outcome.body.toDomain())

        is ApiOutcome.Rejected -> when {
            outcome.error.code in setOf(
                CODE_BINDER_NOT_FOUND,
                "NOT_FOUND"
            ) -> SaveBinderResult.NotFound

            outcome.error.code == CODE_REVISION_CONFLICT -> SaveBinderResult.Conflict

            else -> outcome.error.nameError()?.let { SaveBinderResult.Rejected(it) }
                ?: SaveBinderResult.Failed(RequestFailure.SERVER)
        }

        is ApiOutcome.Failed -> SaveBinderResult.Failed(outcome.failure)
    }

    override suspend fun delete(id: String): DeleteBinderResult =
        when (val outcome = caller.execute { api.deleteBinder(id) }) {
            is ApiOutcome.Success -> DeleteBinderResult.Deleted

            is ApiOutcome.Rejected ->
                if (outcome.error.code in setOf(CODE_BINDER_NOT_FOUND, "NOT_FOUND")) {
                    DeleteBinderResult.NotFound
                } else {
                    DeleteBinderResult.Failed(RequestFailure.SERVER)
                }

            is ApiOutcome.Failed -> DeleteBinderResult.Failed(outcome.failure)
        }

    override suspend fun add(
        binderId: String,
        possessionId: String,
        revision: Int
    ): AddToBinderResult = when (
        val outcome = caller.execute {
            api.addItem(binderId, AddBinderItemDto(possessionId, revision))
        }
    ) {
        is ApiOutcome.Success -> AddToBinderResult.Added

        is ApiOutcome.Rejected -> when (outcome.error.code) {
            CODE_ALREADY_IN_BINDER, CODE_CARD_ALREADY_IN_BINDER -> AddToBinderResult.AlreadyIn
            CODE_REVISION_CONFLICT -> AddToBinderResult.Conflict
            CODE_POSSESSION_NOT_FOUND, CODE_ITEM_NOT_FOUND -> AddToBinderResult.PossessionNotFound
            CODE_BINDER_NOT_FOUND -> AddToBinderResult.BinderNotFound
            else -> AddToBinderResult.Failed(RequestFailure.SERVER)
        }

        is ApiOutcome.Failed -> AddToBinderResult.Failed(outcome.failure)
    }

    override suspend fun remove(
        binderId: String,
        possessionId: String,
        revision: Int
    ): RemoveFromBinderResult =
        when (val outcome = caller.execute { api.removeItem(binderId, possessionId, revision) }) {
            is ApiOutcome.Success -> RemoveFromBinderResult.Removed

            is ApiOutcome.Rejected -> when (outcome.error.code) {
                in NOT_FOUND_CODES -> RemoveFromBinderResult.NotFound
                CODE_REVISION_CONFLICT -> RemoveFromBinderResult.Conflict
                else -> RemoveFromBinderResult.Failed(RequestFailure.SERVER)
            }

            is ApiOutcome.Failed -> RemoveFromBinderResult.Failed(outcome.failure)
        }

    override suspend fun reorder(
        binderId: String,
        entryIds: List<String>,
        revision: Int
    ): ReorderResult = when (
        val outcome = caller.execute {
            api.reorder(binderId, BinderOrderRequestDto(entryIds, revision))
        }
    ) {
        is ApiOutcome.Success -> ReorderResult.Saved(outcome.body.toDomain())

        is ApiOutcome.Rejected -> when (outcome.error.code) {
            "PARTIAL_ORDER" -> ReorderResult.PartiallySaved

            CODE_ORDER_MISMATCH, CODE_INVALID_ORDER, CODE_REVISION_CONFLICT ->
                ReorderResult.OutOfDate

            CODE_BINDER_NOT_FOUND -> ReorderResult.NotFound

            else -> ReorderResult.Failed(RequestFailure.SERVER)
        }

        is ApiOutcome.Failed -> ReorderResult.Failed(outcome.failure)
    }

    private fun ApiErrorDto.nameError(): BinderNameError? =
        errors.firstOrNull { it.field == "name" }?.let { field ->
            BinderNameError.entries.firstOrNull { it.name == field.code }
        }

    private fun BinderSummaryDto.toDomain() =
        BinderSummary(id, name, cardCount, possessionIds.toSet(), color, revision)

    // A possession whose finish the app does not know cannot be shown: it is left out.
    private fun BinderDto.toDomain() = Binder(
        id = id,
        name = name,
        sort = BinderSort.fromApi(sort) ?: BinderSort.CUSTOM,
        entries = entries.mapNotNull { it.toDomain() },
        coverage = coverage?.let { LineageCoverage(it.known, it.total) },
        color = color,
        revision = revision
    )

    private fun BinderEntryDto.toDomain(): BinderEntry? =
        possession.toDomain()?.let { BinderEntry(id, it, position) }

    private companion object {
        const val CODE_BINDER_NOT_FOUND = "BINDER_NOT_FOUND"
        const val CODE_POSSESSION_NOT_FOUND = "POSSESSION_NOT_FOUND"
        const val CODE_ENTRY_NOT_FOUND = "ENTRY_NOT_FOUND"
        const val CODE_ALREADY_IN_BINDER = "ALREADY_IN_BINDER"
        const val CODE_ORDER_MISMATCH = "ORDER_MISMATCH"
        const val CODE_INVALID_ORDER = "INVALID_ORDER"
        const val CODE_REVISION_CONFLICT = "REVISION_CONFLICT"
        const val CODE_CARD_ALREADY_IN_BINDER = "CARD_ALREADY_IN_BINDER"
        const val CODE_ITEM_NOT_FOUND = "ITEM_NOT_FOUND"
        val NOT_FOUND_CODES =
            setOf(CODE_BINDER_NOT_FOUND, CODE_ENTRY_NOT_FOUND, CODE_ITEM_NOT_FOUND)
    }
}
