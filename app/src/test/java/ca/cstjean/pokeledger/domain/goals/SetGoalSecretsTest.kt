package ca.cstjean.pokeledger.domain.goals

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.FakeCatalogRepository
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.goals.goal
import ca.cstjean.pokeledger.ui.goals.target
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetGoalSecretsTest {
    private val catalog = FakeCatalogRepository()
    private val inventory = FakeInventoryRepository()
    private val reader = SetGoalSecrets(catalog, inventory)
    private val secret = card("secret", "Secret").copy(isSecret = true, setId = "set")

    @Test fun existingGoalsShowSecretsOutsideBaseProgress() = runTest {
        catalog.searchResult = SearchResult.Success(PagedResult(listOf(secret), 1, 1))
        inventory.listResult = InventoryResult.Success(
            PagedResult(
                listOf(
                    Possession("h", secret, Finish.HOLO, 1),
                    Possession("r", secret, Finish.REVERSE, 2)
                ),
                1,
                2
            )
        )
        val source = goal(kind = GoalKind.SET, setId = "set", targets = listOf(target(card())))
            .copy(serverProgress = GoalProgress(0, 73))
        val expanded = (reader.expand(source) as GoalResult.Success).goal
        assertEquals(source.progress, expanded.progress)
        assertEquals(3, expanded.secretTargets.single().owned)
        assertEquals(GoalProgress(1, 1, 1, 1, 0), expanded.secretProgress)
        assertEquals(listOf(1), inventory.listCalls)
        assertEquals("set", inventory.filters.single().setId)
        assertTrue(inventory.additions.isEmpty())
        val saved = source.copy(
            targets = listOf(target(secret, quantity = 5, owned = 3, isSecret = true))
        )
        assertEquals(saved, (reader.expand(saved) as GoalResult.Success).goal)
    }

    @Test fun failuresNeverInventMissingOwnershipAndWishlistDoesNotExpand() = runTest {
        val source = goal(kind = GoalKind.SET, setId = "set")
        catalog.searchResult = SearchResult.Failed(RequestFailure.NETWORK)
        assertEquals(GoalResult.Failed(RequestFailure.NETWORK), reader.expand(source))
        catalog.searchResult = SearchResult.Success(PagedResult(listOf(secret), 1, 1))
        inventory.listResult = InventoryResult.Failed(RequestFailure.SERVER)
        assertEquals(GoalResult.Failed(RequestFailure.SERVER), reader.expand(source))
        val wishlist = source.copy(kind = GoalKind.WISHLIST)
        assertEquals(GoalResult.Success(wishlist), reader.expand(wishlist))
    }
}
