package ca.cstjean.pokeledger.data.binders.remote

import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import kotlinx.serialization.Serializable

// JSON shapes of the binders contract (C1 of the plan, docs/api/binders-contract.md). Colours are `#RRGGBB` or null
// (the default colour); the revision grows with every change of the binder.

/** A binder in the list. [possessionIds] is only filled with the `cardId` filter of `GET /binders`. */
@Serializable
data class BinderSummaryDto(
    val id: String,
    val name: String,
    val cardCount: Int,
    val possessionIds: List<String> = emptyList(),
    val color: String? = null,
    val revision: Int = 0
)

@Serializable
data class BinderListDto(val items: List<BinderSummaryDto>)

@Serializable
data class CreateBinderDto(val name: String, val color: String?)

/** Name and colour are always sent; [color] null restores the default colour. */
@Serializable
data class UpdateBinderDto(val name: String, val color: String?, val expectedRevision: Int)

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
    val coverage: LineageCoverageDto? = null,
    val color: String? = null,
    val revision: Int = 0
)

@Serializable
data class AddBinderItemDto(val itemId: String, val expectedRevision: Int)

@Serializable
data class BinderOrderRequestDto(val entryIds: List<String>, val expectedRevision: Int)

@Serializable
data class DeletedBinderDto(val id: String)

@Serializable
data class RemovedEntryDto(val id: String)

/** Body of main's `PUT /binders/{id}` (rename only): the colour is not kept by main. */
@Serializable
data class BinderNameRequestDto(val name: String)
