package ca.cstjean.pokeledger.data.binders.remote

import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import kotlinx.serialization.Serializable

// JSON shapes of the binders contract (binders-contract.md, proposed: Core has no such route yet).

/** A binder in the list. [possessionIds] is only filled with the `cardId` filter of `GET /binders`. */
@Serializable
data class BinderSummaryDto(
    val id: String,
    val name: String,
    val cardCount: Int,
    val possessionIds: List<String> = emptyList()
)

@Serializable
data class BinderListDto(val items: List<BinderSummaryDto>)

@Serializable
data class BinderNameRequestDto(val name: String)

/** A possession placed in a binder: [position] is its place in the personal order (from 1). */
@Serializable
data class BinderEntryDto(val id: String, val possession: PossessionDto, val position: Int)

@Serializable
data class LineageCoverageDto(val known: Int, val total: Int)

@Serializable
data class BinderDto(
    val id: String,
    val name: String,
    val sort: String,
    val entries: List<BinderEntryDto>,
    val coverage: LineageCoverageDto? = null
)

@Serializable
data class AddToBinderRequestDto(val possessionId: String)

@Serializable
data class BinderOrderRequestDto(val entryIds: List<String>)

@Serializable
data class DeletedBinderDto(val id: String)

@Serializable
data class RemovedEntryDto(val id: String)
