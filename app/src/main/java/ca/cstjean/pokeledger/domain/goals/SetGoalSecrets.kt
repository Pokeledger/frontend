package ca.cstjean.pokeledger.domain.goals

import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import javax.inject.Inject

/** Includes all secrets using existing read routes; opening a goal never writes it. */
class SetGoalSecrets @Inject constructor(
    private val catalog: CatalogRepository,
    private val inventory: InventoryRepository
) {
    @Suppress("ReturnCount") // Stop on an incomplete catalogue page.
    suspend fun cards(setId: String): SearchResult {
        val found = linkedMapOf<String, CatalogCard>()
        val seen = mutableSetOf<String>()
        var page = 1
        var total: Int? = null
        do {
            when (
                val result = catalog.browse(
                    CardQuery(setId = setId, rarity = CardQuery.SECRET),
                    page
                )
            ) {
                is SearchResult.Failed -> return result

                is SearchResult.Success -> {
                    val read = result.cards
                    val changedTotal = total != null && total != read.total
                    val emptyPage = read.hasMore && read.items.isEmpty()
                    val duplicate = read.items.any { !seen.add(it.id) }
                    if (changedTotal || emptyPage || duplicate) {
                        return SearchResult.Failed(RequestFailure.SERVER)
                    }
                    total = read.total
                    read.items.filter { it.isSecret == true }.forEach { found[it.id] = it }
                    if (!read.hasMore) break
                    page++
                }
            }
        } while (true)
        if (found.size != total) return SearchResult.Failed(RequestFailure.SERVER)
        return SearchResult.Success(PagedResult(found.values.toList(), 1, found.size))
    }

    @Suppress("ReturnCount") // Abort incomplete reads instead of inventing ownership or progress.
    suspend fun expand(goal: Goal): GoalResult {
        val setId =
            goal.setId?.takeIf { goal.kind == GoalKind.SET } ?: return GoalResult.Success(goal)
        val result = cards(setId)
        if (result is SearchResult.Failed) return GoalResult.Failed(result.failure)
        val explicit = goal.targets.map { it.card.id }.toSet()
        val missing = (result as SearchResult.Success).cards.items.filterNot { it.id in explicit }
        if (missing.isEmpty()) return GoalResult.Success(goal)
        val inventory = ownedInSet(setId)
        if (inventory is InventoryResult.Failed) return GoalResult.Failed(inventory.failure)
        val owned = (inventory as InventoryResult.Success).possessions.items.groupBy { it.card.id }
        val targets = goal.targets + missing.map { card ->
            val quantity = owned[card.id].orEmpty().sumOf { it.quantity.toLong() }
            GoalTarget(
                card,
                1,
                Priority.MEDIUM,
                quantity.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                true
            )
        }
        return GoalResult.Success(goal.copy(targets = targets, serverSecretProgress = null))
    }

    @Suppress("ReturnCount") // A partial or inconsistent inventory must not become a quantity.
    private suspend fun ownedInSet(setId: String): InventoryResult {
        val found = mutableListOf<Possession>()
        val seen = mutableSetOf<String>()
        var page = 1
        var total: Int? = null
        do {
            when (val read = inventory.list(page, InventoryFilter(setId = setId), PAGE_SIZE)) {
                is InventoryResult.Failed -> return read

                is InventoryResult.Success -> {
                    val items = read.possessions
                    val changedTotal = total != null && total != items.total
                    val emptyPage = items.items.isEmpty() && seen.size < items.total
                    val duplicate = items.items.any { !seen.add(it.id) }
                    if (changedTotal || emptyPage || duplicate) {
                        return InventoryResult.Failed(RequestFailure.SERVER)
                    }
                    total = items.total
                    found += items.items
                    if (page.toLong() * PAGE_SIZE >= items.total) {
                        break
                    }
                    page++
                }
            }
        } while (true)
        if (found.size != total) return InventoryResult.Failed(RequestFailure.SERVER)
        return InventoryResult.Success(PagedResult(found, 1, found.size))
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}
